package com.example.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Cryptographic and signature verification utility for Callify Smart Update System.
 * Ensures downloaded patches and reconstructed APKs are authentic, uncorrupted,
 * match the expected package/version, and are signed with the matching key.
 */
object CallifyUpdateCrypto {
    private const val TAG = "CallifyUpdateCrypto"
    private val SHA256_REGEX = Regex("^[a-fA-F0-9]{64}$")

    private fun logI(msg: String) {
        runCatching { Log.i(TAG, msg) }.onFailure { println("[$TAG] $msg") }
    }

    private fun logW(msg: String) {
        runCatching { Log.w(TAG, msg) }.onFailure { println("[$TAG WARN] $msg") }
    }

    private fun logE(msg: String, tr: Throwable? = null) {
        runCatching { Log.e(TAG, msg, tr) }.onFailure { println("[$TAG ERROR] $msg ${tr?.message.orEmpty()}") }
    }

    /**
     * Returns true strictly when [hash] is a valid 64-character hexadecimal SHA-256 string.
     */
    fun isValidSha256(hash: String?): Boolean {
        if (hash.isNullOrBlank()) return false
        return SHA256_REGEX.matches(hash.trim())
    }

    /**
     * Calculates the lowercase hex SHA-256 digest of a given file.
     */
    fun calculateSha256(file: File): String {
        if (!file.exists() || !file.canRead()) return ""
        return file.inputStream().use { calculateSha256(it) }
    }

    /**
     * Calculates the lowercase hex SHA-256 digest of an input stream.
     */
    fun calculateSha256(inputStream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65536)
        var read: Int
        while (inputStream.read(buffer).also { read = it } != -1) {
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Computes the lowercase hex SHA-256 digest of a raw byte array.
     */
    fun sha256Bytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(bytes)
        return hash.joinToString("") { "%02x".format(it) }
    }

    /**
     * Verifies that the archive file's SHA-256 exactly matches the expected 64-char hex hash.
     */
    fun verifyChecksum(file: File, expectedSha256: String): Boolean {
        if (!isValidSha256(expectedSha256)) {
            logE("Expected SHA-256 is missing or malformed.")
            return false
        }
        if (!file.exists() || !file.canRead()) {
            logE("File does not exist or cannot be read for checksum: ${file.absolutePath}")
            return false
        }
        val actual = calculateSha256(file)
        val matches = actual.equals(expectedSha256.trim(), ignoreCase = true)
        if (!matches) {
            logE("SHA-256 mismatch! Expected: ${expectedSha256.trim()}, Actual: $actual")
        }
        return matches
    }

    /**
     * Pure helper comparing installed signing certificate SHA-256 digests against
     * a candidate APK's signing certificate SHA-256 digests.
     * Both sets must be non-empty and share at least one exact digest.
     */
    fun compareSignatureDigests(
        installedDigests: Set<String>,
        candidateDigests: Set<String>
    ): Boolean {
        val normalizedInstalled = installedDigests.map { it.trim().lowercase() }.filter { isValidSha256(it) }.toSet()
        val normalizedCandidate = candidateDigests.map { it.trim().lowercase() }.filter { isValidSha256(it) }.toSet()
        if (normalizedInstalled.isEmpty() || normalizedCandidate.isEmpty()) {
            logE("Signature digest set empty or invalid; refusing verification.")
            return false
        }
        val matched = normalizedInstalled.any { it in normalizedCandidate }
        if (!matched) {
            logE("Signature digest mismatch! Installed: $normalizedInstalled, Candidate: $normalizedCandidate")
        }
        return matched
    }

    /**
     * Verifies that the APK's digital signing certificate matches the currently installed
     * application's signing certificate byte-for-byte. Prevents INSTALL_FAILED_UPDATE_INCOMPATIBLE.
     */
    fun verifyApkSignatureMatches(context: Context, archiveFile: File): Boolean {
        if (!archiveFile.exists() || !archiveFile.canRead() || archiveFile.length() == 0L) {
            logE("Target APK missing or unreadable: ${archiveFile.absolutePath}")
            return false
        }
        return try {
            val pm = context.packageManager
            val installedDigests = getInstalledSignatures(context, pm).map { sha256Bytes(it) }.toSet()
            if (installedDigests.isEmpty()) {
                logW("No installed signatures found for current app")
                return false
            }

            val archiveDigests = getArchiveSignatures(pm, archiveFile).map { sha256Bytes(it) }.toSet()
            if (archiveDigests.isEmpty()) {
                logE("Failed to read signatures from target APK: ${archiveFile.absolutePath}")
                return false
            }

            val matches = compareSignatureDigests(installedDigests, archiveDigests)
            if (matches) {
                logI("Signature verification SUCCESS.")
            }
            matches
        } catch (e: Exception) {
            logE("Error checking APK signatures", e)
            false
        }
    }

    /**
     * Verifies package name match, optional minimum versionCode, and signing certificate match
     * before handing a candidate APK to Android's Package Installer.
     */
    fun verifyCandidateApkMatchesInstalled(
        context: Context,
        archiveFile: File,
        minVersionCode: Int? = null
    ): Boolean {
        if (!archiveFile.exists() || !archiveFile.canRead() || archiveFile.length() == 0L) {
            logE("Candidate APK missing or empty: ${archiveFile.absolutePath}")
            return false
        }
        return try {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val archiveInfo = pm.getPackageArchiveInfo(archiveFile.absolutePath, flags)
            if (archiveInfo == null) {
                logE("PackageManager failed to parse candidate APK archive.")
                return false
            }
            if (archiveInfo.packageName != context.packageName) {
                logE("Package name mismatch! Expected: ${context.packageName}, Found: ${archiveInfo.packageName}")
                return false
            }
            if (minVersionCode != null) {
                val candidateCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    (archiveInfo.longVersionCode and 0xFFFFFFFFL).toInt()
                } else {
                    @Suppress("DEPRECATION")
                    archiveInfo.versionCode
                }
                if (candidateCode < minVersionCode) {
                    logE("Candidate versionCode ($candidateCode) is lower than expected ($minVersionCode).")
                    return false
                }
            }
            verifyApkSignatureMatches(context, archiveFile)
        } catch (e: Exception) {
            logE("Error validating candidate APK metadata", e)
            false
        }
    }

    private fun getInstalledSignatures(context: Context, pm: PackageManager): List<ByteArray> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners?.map { it.toByteArray() }
                ?: info.signingInfo?.signingCertificateHistory?.map { it.toByteArray() }
                ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            info.signatures?.map { it.toByteArray() } ?: emptyList()
        }
    }

    private fun getArchiveSignatures(pm: PackageManager, archiveFile: File): List<ByteArray> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val archiveInfo = pm.getPackageArchiveInfo(archiveFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            archiveInfo?.signingInfo?.apkContentsSigners?.map { it.toByteArray() }
                ?: archiveInfo?.signingInfo?.signingCertificateHistory?.map { it.toByteArray() }
                ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            val archiveInfo = pm.getPackageArchiveInfo(archiveFile.absolutePath, PackageManager.GET_SIGNATURES)
            archiveInfo?.signatures?.map { it.toByteArray() } ?: emptyList()
        }
    }

    /**
     * Checks if the device has sufficient free space to process the update.
     */
    fun hasSufficientSpace(
        directory: File,
        requiredBytes: Long,
        safetyBufferBytes: Long = 30 * 1024 * 1024L,
        availableBytesOverride: Long? = null
    ): Boolean {
        val available = availableBytesOverride ?: directory.freeSpace
        val required = requiredBytes.coerceAtLeast(0L) + safetyBufferBytes.coerceAtLeast(0L)
        val hasSpace = available >= required
        if (!hasSpace) {
            logW("Insufficient storage. Available: ${available / 1024 / 1024}MB, Required: ${required / 1024 / 1024}MB")
        }
        return hasSpace
    }
}
