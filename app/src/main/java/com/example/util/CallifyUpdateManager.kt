package com.example.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

data class DeltaPatchInfo(
    val fromVersionCode: Int,
    val patchUrl: String,
    val patchSha256: String,
    val patchSizeBytes: Long,
    val targetApkSha256: String
)

data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val releaseDate: String,
    val releaseNotes: List<String>,
    val fullApkUrl: String,
    val fullApkSha256: String,
    val fullApkSizeBytes: Long,
    val deltaUpdates: List<DeltaPatchInfo> = emptyList(),
    val isMandatory: Boolean = false
)

sealed interface UpdateState {
    object Idle : UpdateState
    object Checking : UpdateState
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateState
    data class Available(
        val manifest: UpdateManifest,
        val deltaPatch: DeltaPatchInfo?,
        val canUseDelta: Boolean,
        val storageWarning: String? = null
    ) : UpdateState
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val isDelta: Boolean,
        val statusMessage: String
    ) : UpdateState
    data class Patching(
        val progress: Float,
        val statusMessage: String
    ) : UpdateState
    data class Verifying(
        val step: String
    ) : UpdateState
    data class ReadyToInstall(
        val apkFile: File,
        val isDeltaReconstructed: Boolean,
        val versionLabel: String,
        val apkSizeFormatted: String
    ) : UpdateState
    data class Error(
        val message: String,
        val canRetryFull: Boolean = false,
        val failedManifest: UpdateManifest? = null
    ) : UpdateState
}

/**
 * Callify Hybrid Smart Update Manager.
 * Handles zero-budget version checking (Firestore Spark read-only manifest + optional HTTPS JSON),
 * verified binary delta patching, mandatory SHA-256 & signature verification, automatic Full APK
 * fallback, and safe PackageInstaller handoff.
 */
class CallifyUpdateManager(
    private val context: Context,
    private val manifestProvider: (suspend (customUrl: String?) -> UpdateManifest?)? = null,
    private val downloader: (url: String, outFile: File, onProgress: (Long, Long) -> Unit) -> Boolean =
        Companion::defaultDownloadFileWithProgress,
    private val signatureVerifier: (Context, File) -> Boolean =
        CallifyUpdateCrypto::verifyApkSignatureMatches,
    private val candidateVerifier: (Context, File, Int?) -> Boolean =
        CallifyUpdateCrypto::verifyCandidateApkMatchesInstalled,
    private val installedApkFileProvider: () -> File = { File(context.applicationInfo.sourceDir) },
    private val storageFreeSpaceProvider: () -> Long = {
        File(context.cacheDir, "updates").apply { mkdirs() }.freeSpace
    },
    currentVersionCodeOverride: Int? = null,
    currentVersionNameOverride: String? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = runCatching { context.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
            if (dbId.isNotBlank()) FirebaseFirestore.getInstance(dbId) else FirebaseFirestore.getInstance()
        }.getOrNull()
    }
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    // Current app version details
    val currentVersionCode: Int = currentVersionCodeOverride ?: try {
        val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            (pInfo.longVersionCode and 0xFFFFFFFFL).toInt()
        } else {
            @Suppress("DEPRECATION")
            pInfo.versionCode
        }
    } catch (_: Exception) {
        BuildConfig.VERSION_CODE
    }

    val currentVersionName: String = currentVersionNameOverride ?: try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: BuildConfig.VERSION_NAME
    } catch (_: Exception) {
        BuildConfig.VERSION_NAME
    }

    private val updatesDir: File by lazy {
        File(context.cacheDir, "updates").apply { mkdirs() }
    }

    /**
     * Checks remote manifest for available updates.
     * Queries Firestore `app_updates/latest` first, then optional HTTPS JSON manifest URL.
     * Never falls back to fabricated/placeholder update entries.
     */
    fun checkForUpdates(customManifestUrl: String? = null) {
        scope.launch {
            checkForUpdatesSuspend(customManifestUrl)
        }
    }

    /**
     * Zero-Budget Spark real-time listener watching `app_updates/latest`.
     * Uses 1 initial read per app session and delivers live updates while open.
     * Caller must call `registration.remove()` when leaving scope.
     */
    fun startManifestListener(
        onUpdateAvailable: (UpdateManifest) -> Unit
    ): ListenerRegistration? {
        val db = firestore ?: return null
        return runCatching {
            db.collection("app_updates").document("latest")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        logD("Manifest listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    val data = snapshot?.data ?: return@addSnapshotListener
                    val manifest = parseManifestMap(data) ?: return@addSnapshotListener
                    if (manifest.versionCode > currentVersionCode) {
                        onUpdateAvailable(manifest)
                    }
                }
        }.getOrNull()
    }

    suspend fun checkForUpdatesSuspend(customManifestUrl: String? = null) {
        _updateState.value = UpdateState.Checking
        try {
            val manifest = if (manifestProvider != null) {
                manifestProvider.invoke(customManifestUrl)
            } else {
                fetchManifest(customManifestUrl)
            }

            if (manifest == null) {
                _updateState.value = UpdateState.Error(
                    "No published update manifest is available yet. Configure an HTTPS release manifest URL or seed Firestore app_updates/latest."
                )
                return
            }

            if (!isPublishableManifest(manifest)) {
                _updateState.value = UpdateState.Error(
                    "Update manifest is invalid or incomplete (requires HTTPS release URL, file size, and 64-character SHA-256)."
                )
                return
            }

            if (manifest.versionCode <= currentVersionCode) {
                _updateState.value = UpdateState.UpToDate(currentVersionName, currentVersionCode)
                return
            }

            val delta = manifest.deltaUpdates.firstOrNull {
                isUsableDelta(it, currentVersionCode, manifest)
            }
            val baseApk = installedApkFileProvider()
            val baseApkAccessible = baseApk.exists() && baseApk.canRead()
            val availableBytes = storageFreeSpaceProvider()

            val deltaRequiredBytes = if (delta != null) {
                delta.patchSizeBytes + manifest.fullApkSizeBytes
            } else {
                Long.MAX_VALUE
            }
            val hasDeltaSpace = delta != null && CallifyUpdateCrypto.hasSufficientSpace(
                directory = updatesDir,
                requiredBytes = deltaRequiredBytes,
                safetyBufferBytes = SAFETY_BUFFER_BYTES,
                availableBytesOverride = availableBytes
            )
            val hasFullSpace = CallifyUpdateCrypto.hasSufficientSpace(
                directory = updatesDir,
                requiredBytes = manifest.fullApkSizeBytes,
                safetyBufferBytes = SAFETY_BUFFER_BYTES,
                availableBytesOverride = availableBytes
            )

            val canUseDelta = delta != null && baseApkAccessible && hasDeltaSpace

            val storageWarning = when {
                !hasFullSpace -> {
                    val needed = manifest.fullApkSizeBytes + SAFETY_BUFFER_BYTES
                    "Low storage: at least ${formatBytes(needed)} free space required to download this update."
                }
                delta != null && baseApkAccessible && !hasDeltaSpace -> {
                    val needed = delta.patchSizeBytes + manifest.fullApkSizeBytes + SAFETY_BUFFER_BYTES
                    "Low storage for delta reconstruction (needs ${formatBytes(needed)}). Full APK download will be used instead."
                }
                else -> null
            }

            _updateState.value = UpdateState.Available(
                manifest = manifest,
                deltaPatch = if (canUseDelta) delta else null,
                canUseDelta = canUseDelta,
                storageWarning = storageWarning
            )
        } catch (e: Exception) {
            logE("Check update failed", e)
            _updateState.value = UpdateState.Error(
                "Failed to check for updates: ${e.localizedMessage ?: "Network error"}"
            )
        }
    }

    /**
     * Starts the update process using verified Delta patching if feasible,
     * with automatic Full APK fallback on non-security delta errors.
     * Signature mismatches always abort immediately without fallback.
     */
    fun startUpdate(manifest: UpdateManifest, preferDelta: Boolean = true) {
        scope.launch {
            startUpdateSuspend(manifest, preferDelta)
        }
    }

    suspend fun startUpdateSuspend(manifest: UpdateManifest, preferDelta: Boolean = true) {
        if (!isPublishableManifest(manifest)) {
            _updateState.value = UpdateState.Error(
                "Update blocked: release metadata is incomplete or uses an invalid/placeholder URL or checksum.",
                canRetryFull = false
            )
            return
        }

        if (manifest.versionCode <= currentVersionCode) {
            _updateState.value = UpdateState.UpToDate(currentVersionName, currentVersionCode)
            return
        }

        val availableBytes = storageFreeSpaceProvider()
        val delta = manifest.deltaUpdates.firstOrNull {
            isUsableDelta(it, currentVersionCode, manifest)
        }
        val baseApk = installedApkFileProvider()

        if (preferDelta && delta != null && baseApk.exists() && baseApk.canRead()) {
            val hasDeltaSpace = CallifyUpdateCrypto.hasSufficientSpace(
                directory = updatesDir,
                requiredBytes = delta.patchSizeBytes + manifest.fullApkSizeBytes,
                safetyBufferBytes = SAFETY_BUFFER_BYTES,
                availableBytesOverride = availableBytes
            )

            if (hasDeltaSpace) {
                val handled = attemptDeltaUpdate(manifest, delta, baseApk)
                if (handled) return

                logW("Delta update failed. Engaging Full APK fallback...")
                _updateState.value = UpdateState.Downloading(
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = manifest.fullApkSizeBytes,
                    isDelta = false,
                    statusMessage = "Delta update failed. Falling back to Full APK (${formatBytes(manifest.fullApkSizeBytes)})..."
                )
            } else {
                logW("Insufficient storage for delta reconstruction; checking Full APK fallback.")
            }
        }

        val hasFullSpace = CallifyUpdateCrypto.hasSufficientSpace(
            directory = updatesDir,
            requiredBytes = manifest.fullApkSizeBytes,
            safetyBufferBytes = SAFETY_BUFFER_BYTES,
            availableBytesOverride = availableBytes
        )
        if (!hasFullSpace) {
            val needed = manifest.fullApkSizeBytes + SAFETY_BUFFER_BYTES
            _updateState.value = UpdateState.Error(
                "Insufficient storage space. Free at least ${formatBytes(needed)} and try again.",
                canRetryFull = false
            )
            return
        }

        performFullApkDownload(manifest)
    }

    /**
     * Returns true when the flow ended (either ReadyToInstall or a fatal security error
     * that must NOT fall back). Returns false to trigger Full APK fallback.
     */
    private suspend fun attemptDeltaUpdate(
        manifest: UpdateManifest,
        delta: DeltaPatchInfo,
        baseApk: File
    ): Boolean = withContext(dispatcher) {
        val patchFile = File(updatesDir, "patch_${delta.fromVersionCode}_to_${manifest.versionCode}.patch")
        val reconstructedApk = File(updatesDir, "Callify_v${manifest.versionName}_reconstructed.apk")

        try {
            val expectedTargetSha256 = delta.targetApkSha256.ifBlank { manifest.fullApkSha256 }
            if (!CallifyUpdateCrypto.isValidSha256(delta.patchSha256) ||
                !CallifyUpdateCrypto.isValidSha256(expectedTargetSha256)
            ) {
                logE("Delta checksum metadata missing or invalid; refusing delta path.")
                return@withContext false
            }

            // 1. Download Delta Patch
            _updateState.value = UpdateState.Downloading(
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = delta.patchSizeBytes,
                isDelta = true,
                statusMessage = "Downloading lightweight patch (${formatBytes(delta.patchSizeBytes)})..."
            )

            val downloaded = downloader(delta.patchUrl, patchFile) { dl, total ->
                val progress = if (total > 0) (dl.toFloat() / total).coerceIn(0f, 1f) else 0f
                _updateState.value = UpdateState.Downloading(
                    progress = progress,
                    downloadedBytes = dl,
                    totalBytes = total,
                    isDelta = true,
                    statusMessage = "Downloading patch: ${(progress * 100).toInt()}% (${formatBytes(dl)} / ${formatBytes(total)})"
                )
            }

            if (!downloaded || !patchFile.exists() || patchFile.length() == 0L) {
                logE("Patch download failed or incomplete")
                patchFile.delete()
                return@withContext false
            }

            // 2. Mandatory Patch SHA-256 verification
            _updateState.value = UpdateState.Verifying("Verifying patch checksum...")
            if (!CallifyUpdateCrypto.verifyChecksum(patchFile, delta.patchSha256)) {
                logE("Patch SHA-256 checksum mismatch!")
                patchFile.delete()
                return@withContext false
            }

            // 3. Apply Delta Patch to construct Target APK
            _updateState.value = UpdateState.Patching(0f, "Reconstructing APK from local base...")
            val patchOk = CallifyDeltaPatcher.applyPatch(baseApk, patchFile, reconstructedApk) { p ->
                _updateState.value = UpdateState.Patching(p, "Reconstructing Callify: ${(p * 100).toInt()}%")
            }

            if (!patchOk || !reconstructedApk.exists() || reconstructedApk.length() == 0L) {
                logE("Delta patching reconstruction failed")
                patchFile.delete()
                reconstructedApk.delete()
                return@withContext false
            }

            // 4. Mandatory Reconstructed APK SHA-256 verification
            _updateState.value = UpdateState.Verifying("Verifying reconstructed APK SHA-256...")
            if (!CallifyUpdateCrypto.verifyChecksum(reconstructedApk, expectedTargetSha256)) {
                logE("Reconstructed APK SHA-256 verification failed!")
                patchFile.delete()
                reconstructedApk.delete()
                return@withContext false
            }

            // 5. Mandatory Digital Signature check against installed app
            _updateState.value = UpdateState.Verifying("Validating digital signature...")
            val sigMatches = signatureVerifier(context, reconstructedApk)
            if (!sigMatches) {
                logE("Digital signature mismatch on reconstructed APK! Blocking installation.")
                patchFile.delete()
                reconstructedApk.delete()
                _updateState.value = UpdateState.Error(
                    "Security Alert: Reconstructed APK signature does not match installed app! Installation blocked.",
                    canRetryFull = false
                )
                return@withContext true // Fatal security error: do not fallback
            }

            patchFile.delete()

            _updateState.value = UpdateState.ReadyToInstall(
                apkFile = reconstructedApk,
                isDeltaReconstructed = true,
                versionLabel = "v${manifest.versionName}",
                apkSizeFormatted = formatBytes(reconstructedApk.length())
            )
            true
        } catch (e: Exception) {
            logE("Exception during delta update", e)
            patchFile.delete()
            reconstructedApk.delete()
            false
        }
    }

    private suspend fun performFullApkDownload(manifest: UpdateManifest) = withContext(dispatcher) {
        val targetApk = File(updatesDir, "Callify_v${manifest.versionName}_full.apk")
        try {
            if (!isValidHttpsReleaseUrl(manifest.fullApkUrl) ||
                !CallifyUpdateCrypto.isValidSha256(manifest.fullApkSha256)
            ) {
                _updateState.value = UpdateState.Error(
                    "Security Alert: Full APK URL or SHA-256 checksum is missing or invalid. Download blocked.",
                    canRetryFull = false
                )
                return@withContext
            }

            _updateState.value = UpdateState.Downloading(
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = manifest.fullApkSizeBytes,
                isDelta = false,
                statusMessage = "Downloading complete APK (${formatBytes(manifest.fullApkSizeBytes)})..."
            )

            val ok = downloader(manifest.fullApkUrl, targetApk) { dl, total ->
                val progress = if (total > 0) (dl.toFloat() / total).coerceIn(0f, 1f) else 0f
                _updateState.value = UpdateState.Downloading(
                    progress = progress,
                    downloadedBytes = dl,
                    totalBytes = total,
                    isDelta = false,
                    statusMessage = "Downloading Callify: ${(progress * 100).toInt()}% (${formatBytes(dl)} / ${formatBytes(total)})"
                )
            }

            if (!ok || !targetApk.exists() || targetApk.length() == 0L) {
                targetApk.delete()
                _updateState.value = UpdateState.Error(
                    "Full APK download failed. Please retry.",
                    canRetryFull = true,
                    failedManifest = manifest
                )
                return@withContext
            }

            // Mandatory Full APK SHA-256 verification
            _updateState.value = UpdateState.Verifying("Verifying APK integrity (SHA-256)...")
            if (!CallifyUpdateCrypto.verifyChecksum(targetApk, manifest.fullApkSha256)) {
                targetApk.delete()
                _updateState.value = UpdateState.Error(
                    "Downloaded APK checksum verification failed. The file may be corrupt.",
                    canRetryFull = true,
                    failedManifest = manifest
                )
                return@withContext
            }

            // Mandatory Digital Signature verification
            _updateState.value = UpdateState.Verifying("Verifying APK digital signature...")
            val sigMatches = signatureVerifier(context, targetApk)
            if (!sigMatches) {
                targetApk.delete()
                _updateState.value = UpdateState.Error(
                    "Security Alert: APK digital signature does not match installed application! Update blocked.",
                    canRetryFull = false
                )
                return@withContext
            }

            _updateState.value = UpdateState.ReadyToInstall(
                apkFile = targetApk,
                isDeltaReconstructed = false,
                versionLabel = "v${manifest.versionName}",
                apkSizeFormatted = formatBytes(targetApk.length())
            )
        } catch (e: Exception) {
            logE("Full APK download error", e)
            targetApk.delete()
            _updateState.value = UpdateState.Error(
                "Update download failed: ${e.localizedMessage ?: "Unknown error"}",
                canRetryFull = true,
                failedManifest = manifest
            )
        }
    }

    /**
     * Re-verifies package name, versionCode (> installed), and signing certificate before
     * launching the native Android Package Installer via FileProvider.
     */
    fun launchInstaller(activity: Activity, apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            _updateState.value = UpdateState.Error("APK file not found. Please re-download.")
            return false
        }

        val candidateOk = candidateVerifier(activity, apkFile, currentVersionCode + 1)
        if (!candidateOk) {
            apkFile.delete()
            _updateState.value = UpdateState.Error(
                "Security Alert: APK verification failed (package, version, or signature mismatch). Installation blocked.",
                canRetryFull = false
            )
            return false
        }

        // Android 8.0 (API 26+) Install Unknown Apps check
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!activity.packageManager.canRequestPackageInstalls()) {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${activity.packageName}")
                }
                activity.startActivity(intent)
                return false
            }
        }

        return try {
            val apkUri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                apkFile
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }

            activity.startActivity(installIntent)
            true
        } catch (e: Exception) {
            logE("Failed to launch package installer", e)
            _updateState.value = UpdateState.Error(
                "Could not launch package installer: ${e.localizedMessage}"
            )
            false
        }
    }

    private suspend fun fetchManifest(customUrl: String?): UpdateManifest? = withContext(dispatcher) {
        // 1. Try Firestore first (Zero-Budget, 1 read under Spark free quota)
        try {
            val db = firestore
            if (db != null) {
                val doc = db.collection("app_updates").document("latest").get().await()
                if (doc.exists() && doc.data != null) {
                    val parsed = parseManifestMap(doc.data!!)
                    if (parsed != null) return@withContext parsed
                    logW("Firestore app_updates/latest exists but failed strict manifest validation.")
                }
            }
        } catch (e: Exception) {
            logD("Firestore manifest not available or not seeded: ${e.message}")
        }

        // 2. Optional HTTPS JSON manifest fallback (only when a valid non-placeholder URL is configured)
        val targetUrl = (customUrl ?: DEFAULT_GITHUB_MANIFEST_URL).trim()
        if (!isValidHttpsReleaseUrl(targetUrl)) {
            logI("No valid HTTPS manifest URL configured; skipping remote JSON fetch.")
            return@withContext null
        }

        try {
            val conn = URL(targetUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = true
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
                return@withContext parseManifestJson(jsonText)
            }
            logW("Remote manifest HTTP status: ${conn.responseCode}")
        } catch (e: Exception) {
            logD("Remote manifest fetch failed from $targetUrl: ${e.message}")
        }

        return@withContext null
    }

    /**
     * Parses a Firestore document map (`app_updates/latest`) into a strictly validated [UpdateManifest],
     * including `deltaUpdates`. Invalid/incomplete deltas are safely discarded; an invalid base
     * manifest returns null.
     */
    fun parseManifestMap(data: Map<String, Any?>): UpdateManifest? {
        return try {
            val vCode = (data["versionCode"] as? Number)?.toInt() ?: 0
            val vName = (data["versionName"] as? String)?.trim().orEmpty()
            val title = (data["title"] as? String)?.trim().orEmpty().ifBlank { "Callify Update" }
            val releaseDate = (data["releaseDate"] as? String)?.trim().orEmpty()
            val notes = (data["releaseNotes"] as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
                ?: emptyList()
            val fullUrl = (data["fullApkUrl"] as? String)?.trim().orEmpty()
            val fullSha256 = (data["fullApkSha256"] as? String)?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val fullSize = (data["fullApkSizeBytes"] as? Number)?.toLong() ?: 0L
            val isMandatory = (data["isMandatory"] as? Boolean) ?: false

            val rawDeltas = (data["deltaUpdates"] as? List<*>).orEmpty()
            val parsedDeltas = rawDeltas.mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val fromCode = (map["fromVersionCode"] as? Number)?.toInt() ?: return@mapNotNull null
                val patchUrl = (map["patchUrl"] as? String)?.trim().orEmpty()
                val patchSha256 = (map["patchSha256"] as? String)?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val patchSize = (map["patchSizeBytes"] as? Number)?.toLong() ?: 0L
                val targetSha = (map["targetApkSha256"] as? String)
                    ?.trim()
                    ?.lowercase(Locale.ROOT)
                    .orEmpty()
                    .ifBlank { fullSha256 }

                DeltaPatchInfo(
                    fromVersionCode = fromCode,
                    patchUrl = patchUrl,
                    patchSha256 = patchSha256,
                    patchSizeBytes = patchSize,
                    targetApkSha256 = targetSha
                )
            }

            val baseManifest = UpdateManifest(
                versionCode = vCode,
                versionName = vName,
                title = title,
                releaseDate = releaseDate,
                releaseNotes = notes,
                fullApkUrl = fullUrl,
                fullApkSha256 = fullSha256,
                fullApkSizeBytes = fullSize,
                deltaUpdates = emptyList(),
                isMandatory = isMandatory
            )

            if (!isPublishableManifest(baseManifest)) return null

            val usableDeltas = parsedDeltas.filter { isUsableDelta(it, it.fromVersionCode, baseManifest) }
            baseManifest.copy(deltaUpdates = usableDeltas)
        } catch (e: Exception) {
            logE("Error parsing Firestore manifest map", e)
            null
        }
    }

    /**
     * Parses a remote JSON manifest string into a strictly validated [UpdateManifest].
     * Returns null when required Full APK fields, HTTPS URL, size, or SHA-256 are invalid.
     */
    fun parseManifestJson(jsonStr: String): UpdateManifest? {
        return try {
            val root = JSONObject(jsonStr)
            val vCode = root.optInt("versionCode", 0)
            val vName = root.optString("versionName", "").trim()
            val title = root.optString("title", "Callify Smart Update").trim().ifBlank { "Callify Smart Update" }
            val releaseDate = root.optString("releaseDate", "").trim()
            val fullUrl = root.optString("fullApkUrl", "").trim()
            val fullSha256 = root.optString("fullApkSha256", "").trim().lowercase(Locale.ROOT)
            val fullSize = root.optLong("fullApkSizeBytes", 0L)
            val isMandatory = root.optBoolean("isMandatory", false)

            val notes = ArrayList<String>()
            val notesArr = root.optJSONArray("releaseNotes")
            if (notesArr != null) {
                for (i in 0 until notesArr.length()) {
                    val note = notesArr.optString(i).trim()
                    if (note.isNotEmpty()) notes.add(note)
                }
            }

            val parsedDeltas = ArrayList<DeltaPatchInfo>()
            val deltasArr = root.optJSONArray("deltaUpdates")
            if (deltasArr != null) {
                for (i in 0 until deltasArr.length()) {
                    val dObj = deltasArr.optJSONObject(i) ?: continue
                    val fromCode = dObj.optInt("fromVersionCode", 0)
                    if (fromCode <= 0) continue
                    val targetSha = dObj.optString("targetApkSha256", "")
                        .trim()
                        .lowercase(Locale.ROOT)
                        .ifBlank { fullSha256 }
                    parsedDeltas.add(
                        DeltaPatchInfo(
                            fromVersionCode = fromCode,
                            patchUrl = dObj.optString("patchUrl", "").trim(),
                            patchSha256 = dObj.optString("patchSha256", "").trim().lowercase(Locale.ROOT),
                            patchSizeBytes = dObj.optLong("patchSizeBytes", 0L),
                            targetApkSha256 = targetSha
                        )
                    )
                }
            }

            val baseManifest = UpdateManifest(
                versionCode = vCode,
                versionName = vName,
                title = title,
                releaseDate = releaseDate,
                releaseNotes = notes,
                fullApkUrl = fullUrl,
                fullApkSha256 = fullSha256,
                fullApkSizeBytes = fullSize,
                deltaUpdates = emptyList(),
                isMandatory = isMandatory
            )

            if (!isPublishableManifest(baseManifest)) return null

            val usableDeltas = parsedDeltas.filter { isUsableDelta(it, it.fromVersionCode, baseManifest) }
            baseManifest.copy(deltaUpdates = usableDeltas)
        } catch (e: Exception) {
            logE("Error parsing manifest JSON", e)
            null
        }
    }

    fun resetState() {
        _updateState.value = UpdateState.Idle
    }

    fun formatBytes(bytes: Long): String {
        val safeBytes = bytes.coerceAtLeast(0L)
        return when {
            safeBytes >= 1024L * 1024L ->
                String.format(Locale.US, "%.1f MB", safeBytes.toDouble() / (1024L * 1024L))
            safeBytes >= 1024L ->
                String.format(Locale.US, "%.1f KB", safeBytes.toDouble() / 1024L)
            else -> "$safeBytes B"
        }
    }

    fun computeSavingsPercent(fullBytes: Long, patchBytes: Long): Int {
        if (fullBytes <= 0L || patchBytes <= 0L || patchBytes >= fullBytes) return 0
        return (((fullBytes - patchBytes).toDouble() / fullBytes.toDouble()) * 100.0).toInt()
    }

    companion object {
        private const val TAG = "CallifyUpdateManager"
        const val SAFETY_BUFFER_BYTES = 30L * 1024L * 1024L

        /**
         * Intentionally blank until a real public HTTPS release manifest URL is supplied.
         * No placeholder GitHub repository URLs are embedded.
         */
        const val DEFAULT_GITHUB_MANIFEST_URL = ""

        private val PLACEHOLDER_MARKERS = listOf(
            "<your-username>",
            "your-username",
            "placeholder",
            "example.com",
            "github.com/callify/releases",
            "raw.githubusercontent.com/callify/releases"
        )

        private fun logI(msg: String) {
            runCatching { Log.i(TAG, msg) }.onFailure { println("[$TAG] $msg") }
        }

        private fun logD(msg: String) {
            runCatching { Log.d(TAG, msg) }.onFailure { println("[$TAG DEBUG] $msg") }
        }

        private fun logW(msg: String) {
            runCatching { Log.w(TAG, msg) }.onFailure { println("[$TAG WARN] $msg") }
        }

        private fun logE(msg: String, tr: Throwable? = null) {
            runCatching { Log.e(TAG, msg, tr) }.onFailure {
                println("[$TAG ERROR] $msg ${tr?.message.orEmpty()}")
            }
        }

        fun isValidHttpsReleaseUrl(url: String?): Boolean {
            val trimmed = url?.trim().orEmpty()
            if (trimmed.isEmpty() || !trimmed.startsWith("https://", ignoreCase = true)) {
                return false
            }
            val lower = trimmed.lowercase(Locale.ROOT)
            if (PLACEHOLDER_MARKERS.any { lower.contains(it) }) {
                return false
            }
            return try {
                val uri = URI(trimmed)
                uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
            } catch (_: Exception) {
                false
            }
        }

        fun isPublishableManifest(manifest: UpdateManifest): Boolean {
            return manifest.versionCode > 0 &&
                manifest.versionName.isNotBlank() &&
                manifest.fullApkSizeBytes > 0L &&
                CallifyUpdateCrypto.isValidSha256(manifest.fullApkSha256) &&
                isValidHttpsReleaseUrl(manifest.fullApkUrl)
        }

        fun isUsableDelta(
            delta: DeltaPatchInfo,
            fromVersionCode: Int,
            manifest: UpdateManifest
        ): Boolean {
            val expectedTargetSha = delta.targetApkSha256.ifBlank { manifest.fullApkSha256 }
            return delta.fromVersionCode > 0 &&
                delta.fromVersionCode == fromVersionCode &&
                delta.patchSizeBytes > 0L &&
                CallifyUpdateCrypto.isValidSha256(delta.patchSha256) &&
                CallifyUpdateCrypto.isValidSha256(expectedTargetSha) &&
                isValidHttpsReleaseUrl(delta.patchUrl)
        }

        private fun defaultDownloadFileWithProgress(
            urlStr: String,
            outFile: File,
            onProgress: (downloaded: Long, total: Long) -> Unit
        ): Boolean {
            if (!isValidHttpsReleaseUrl(urlStr)) {
                logE("Refusing download from non-HTTPS or placeholder URL: $urlStr")
                return false
            }
            val tempFile = File("${outFile.absolutePath}.tmp")
            return try {
                outFile.parentFile?.mkdirs()
                if (tempFile.exists()) tempFile.delete()

                val conn = URL(urlStr).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.instanceFollowRedirects = true
                conn.connect()

                val responseCode = conn.responseCode
                if (responseCode !in 200..299) {
                    logE("Download failed with HTTP response: $responseCode")
                    return false
                }

                val totalLength = conn.contentLengthLong
                var downloaded = 0L

                BufferedInputStream(conn.inputStream).use { input ->
                    BufferedOutputStream(FileOutputStream(tempFile)).use { output ->
                        val buffer = ByteArray(32768)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, totalLength)
                        }
                        output.flush()
                    }
                }

                if (tempFile.exists() && tempFile.length() > 0L) {
                    if (outFile.exists()) outFile.delete()
                    tempFile.renameTo(outFile)
                } else {
                    tempFile.delete()
                    false
                }
            } catch (e: Exception) {
                logE("Download error for $urlStr", e)
                tempFile.delete()
                false
            }
        }
    }
}
