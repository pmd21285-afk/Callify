package com.example.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.example.data.Message
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

data class PreparedLocalMedia(
    val file: File,
    val relativeStoragePath: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val durationSec: Long = 0L
)

object LocalMediaStore {
    const val MAX_IMAGE_BYTES = 15L * 1024L * 1024L
    const val MAX_VIDEO_BYTES = 50L * 1024L * 1024L
    const val MAX_OTHER_BYTES = 25L * 1024L * 1024L

    private const val MEDIA_ROOT_DIR = "callify_media"
    private const val STAGING_DIR = ".staging"
    private const val BUFFER_SIZE = 16 * 1024

    fun sanitizeIdSegment(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100).ifBlank { "item" }

    fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").take(120).ifBlank { "media_file" }

    fun maxSizeForType(messageType: String): Long = when (messageType) {
        "image" -> MAX_IMAGE_BYTES
        "video" -> MAX_VIDEO_BYTES
        else -> MAX_OTHER_BYTES
    }

    fun isAllowedP2pMime(mimeType: String, mediaType: String): Boolean {
        val m = mimeType.trim().lowercase()
        return when (mediaType) {
            "image" -> m.startsWith("image/")
            "video" -> m.startsWith("video/")
            "voice" -> m.startsWith("audio/")
            "document" -> m == "application/pdf" ||
                m.startsWith("application/vnd.") ||
                m == "text/plain" ||
                m == "application/octet-stream"
            else -> false
        }
    }

    fun isValidP2pSize(sizeBytes: Long, mediaType: String): Boolean =
        sizeBytes > 0L && sizeBytes <= maxSizeForType(mediaType)

    fun mediaRoot(context: Context): File =
        File(context.filesDir, MEDIA_ROOT_DIR).apply { mkdirs() }

    fun stagingFileFor(context: Context, transferId: String): File {
        val dir = File(mediaRoot(context), STAGING_DIR).apply { mkdirs() }
        return File(dir, "${sanitizeIdSegment(transferId)}.part")
    }

    fun buildRelativeStoragePath(chatId: String, messageId: String, fileName: String): String {
        val safeChat = sanitizeIdSegment(chatId)
        val safeMsg = sanitizeIdSegment(messageId)
        val safeName = sanitizeFileName(fileName)
        return "p2p/$safeChat/${safeMsg}_$safeName".take(390)
    }

    fun targetFileForRelativePath(context: Context, relativeStoragePath: String): File {
        val trimmed = relativeStoragePath.removePrefix("p2p/").trimStart('/')
        val segments = trimmed.split('/').filter { it.isNotBlank() && it != "." && it != ".." }
        val file = if (segments.isEmpty()) {
            File(mediaRoot(context), "media_file")
        } else {
            segments.fold(mediaRoot(context)) { acc, seg -> File(acc, seg) }
        }
        file.parentFile?.mkdirs()
        return file
    }

    /**
     * Resolves an already-received or locally-sent media file on this device without needing cloud storage.
     */
    fun resolveLocalFile(context: Context, message: Message): File? {
        if (message.storagePath.startsWith("p2p/")) {
            val candidate = targetFileForRelativePath(context, message.storagePath)
            if (candidate.exists() && candidate.length() > 0L) return candidate
        }
        if (message.mediaLabel.startsWith("/")) {
            val direct = File(message.mediaLabel)
            if (direct.exists() && direct.length() > 0L) return direct
        }
        val safeChat = sanitizeIdSegment(message.chatId)
        val chatDir = File(mediaRoot(context), safeChat)
        if (chatDir.exists() && chatDir.isDirectory) {
            val prefixMsg = "${sanitizeIdSegment(message.id)}_"
            chatDir.listFiles()?.firstOrNull { f ->
                f.isFile && f.length() > 0L && (
                    f.name.startsWith(prefixMsg) ||
                        (message.transferId.isNotBlank() && f.name.startsWith("${sanitizeIdSegment(message.transferId)}_"))
                    )
            }?.let { return it }
        }
        return null
    }

    fun hasLocalMedia(context: Context, message: Message): Boolean =
        resolveLocalFile(context, message) != null

    /**
     * Moves a completed staging `.part` file into its deterministic permanent app-private destination.
     */
    fun promoteStagedFile(
        context: Context,
        stagedFile: File,
        chatId: String,
        messageId: String,
        fileName: String
    ): File {
        val relPath = buildRelativeStoragePath(chatId, messageId, fileName)
        val dest = targetFileForRelativePath(context, relPath)
        if (dest.exists()) dest.delete()
        if (!stagedFile.renameTo(dest)) {
            FileInputStream(stagedFile).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, BUFFER_SIZE)
                }
            }
            stagedFile.delete()
        }
        return dest
    }

    /**
     * Prepares user-selected or recorded media for P2P transfer:
     * - Images are downscaled (max 1280px edge) and compressed as JPEG (~80% quality) off the main thread.
     * - Videos/Voice/Documents are copied into persistent app-private P2P storage.
     * - Computes streaming SHA-256 checksum and exact byte size without loading the file into RAM.
     */
    fun prepareOutgoingMedia(
        context: Context,
        sourceUri: Uri,
        chatId: String,
        messageId: String,
        mediaType: String,
        originalNameHint: String? = null,
        mimeHint: String? = null,
        durationSecHint: Long = 0L
    ): Result<PreparedLocalMedia> {
        return try {
            if (sourceUri == Uri.EMPTY) {
                return Result.failure(IllegalArgumentException("Selected file is invalid."))
            }
            val (rawName, rawMime, rawSize) = inspectUri(context, sourceUri, mediaType)
            val chosenName = sanitizeFileName(originalNameHint?.takeIf { it.isNotBlank() } ?: rawName)
            val chosenMime = normalizeMime(mimeHint?.takeIf { it.isNotBlank() } ?: rawMime, mediaType)

            if (!isAllowedP2pMime(chosenMime, mediaType)) {
                return Result.failure(IllegalArgumentException("Unsupported file format ($chosenMime) for $mediaType."))
            }
            if (mediaType != "image" && rawSize > maxSizeForType(mediaType)) {
                val mb = maxSizeForType(mediaType) / (1024L * 1024L)
                return Result.failure(IllegalArgumentException("File is too large (max ${mb} MB)."))
            }

            val finalName: String
            val finalMime: String
            val relPath: String
            val destFile: File

            if (mediaType == "image") {
                val baseName = chosenName.substringBeforeLast('.').ifBlank { "photo_${System.currentTimeMillis()}" }
                finalName = sanitizeFileName("${baseName}.jpg")
                finalMime = "image/jpeg"
                relPath = buildRelativeStoragePath(chatId, messageId, finalName)
                destFile = targetFileForRelativePath(context, relPath)
                compressImageToFile(context, sourceUri, destFile, maxEdgePx = 1280, quality = 80)
                    ?: return Result.failure(IllegalStateException("Could not read or compress selected image."))
            } else {
                finalName = chosenName
                finalMime = chosenMime
                relPath = buildRelativeStoragePath(chatId, messageId, finalName)
                destFile = targetFileForRelativePath(context, relPath)
                val maxBytes = maxSizeForType(mediaType)
                val copied = copyUriToFile(context, sourceUri, destFile, maxBytes)
                if (copied <= 0L) {
                    destFile.delete()
                    return Result.failure(IllegalArgumentException("Selected file is empty or unreadable."))
                }
            }

            val finalSize = destFile.length()
            if (!isValidP2pSize(finalSize, mediaType)) {
                destFile.delete()
                val mb = maxSizeForType(mediaType) / (1024L * 1024L)
                return Result.failure(IllegalArgumentException("File is empty or exceeds ${mb} MB limit."))
            }

            val sha256 = computeSha256(destFile)
            val resolvedDuration = if (durationSecHint > 0L) {
                durationSecHint
            } else if (mediaType == "video" || mediaType == "voice") {
                extractDurationSeconds(destFile)
            } else {
                0L
            }

            Result.success(
                PreparedLocalMedia(
                    file = destFile,
                    relativeStoragePath = relPath,
                    fileName = finalName,
                    mimeType = finalMime,
                    sizeBytes = finalSize,
                    sha256Hex = sha256,
                    durationSec = resolvedDuration
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun normalizeMime(mime: String, mediaType: String): String {
        val clean = mime.trim().lowercase()
        if (mediaType == "image") {
            return if (clean.startsWith("image/")) clean else "image/jpeg"
        }
        if (mediaType == "document" && !isAllowedP2pMime(clean, "document")) {
            return "application/octet-stream"
        }
        return clean
    }

    fun compressImageToFile(
        context: Context,
        uri: Uri,
        destFile: File,
        maxEdgePx: Int = 1280,
        quality: Int = 80
    ): File? {
        val tempSource = if (uri.scheme == "file") {
            File(uri.path ?: "")
        } else {
            // Copy stream once to a safe temp cache file so Exif, bounds, and bitmap decode never fail from stream exhaustion
            val cacheFile = File(context.cacheDir, "img_src_${System.currentTimeMillis()}_${Thread.currentThread().id}.tmp")
            val copied = copyUriToFile(context, uri, cacheFile, MAX_IMAGE_BYTES)
            if (copied <= 0L) {
                cacheFile.delete()
                return null
            }
            cacheFile
        }

        try {
            if (!tempSource.exists() || tempSource.length() <= 0L) return null

            var orientation = ExifInterface.ORIENTATION_NORMAL
            try {
                val exif = ExifInterface(tempSource.absolutePath)
                orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } catch (_: Exception) {}

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempSource.absolutePath, bounds)

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                // Fallback raw copy if stream is an image container BitmapFactory cannot pre-measure
                destFile.parentFile?.mkdirs()
                tempSource.copyTo(destFile, overwrite = true)
                return if (destFile.exists() && destFile.length() > 0L) destFile else null
            }

            var sampleSize = 1
            while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxEdgePx * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(tempSource.absolutePath, decodeOpts)
                ?: run {
                    destFile.parentFile?.mkdirs()
                    tempSource.copyTo(destFile, overwrite = true)
                    return if (destFile.exists() && destFile.length() > 0L) destFile else null
                }

            var rotated: Bitmap = decoded
            try {
                val degrees = when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
                val currentMax = max(decoded.width, decoded.height)
                val scale = if (currentMax > maxEdgePx) maxEdgePx.toFloat() / currentMax.toFloat() else 1f
                if (degrees != 0f || scale < 1f) {
                    val matrix = Matrix().apply {
                        if (scale < 1f) postScale(scale, scale)
                        if (degrees != 0f) postRotate(degrees)
                    }
                    val transformed = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    if (transformed !== decoded) {
                        decoded.recycle()
                        rotated = transformed
                    }
                }

                destFile.parentFile?.mkdirs()
                var q = quality.coerceIn(50, 95)
                FileOutputStream(destFile).use { out ->
                    rotated.compress(Bitmap.CompressFormat.JPEG, q, out)
                }
                while (destFile.length() > MAX_IMAGE_BYTES && q > 55) {
                    q -= 15
                    FileOutputStream(destFile).use { out ->
                        rotated.compress(Bitmap.CompressFormat.JPEG, q, out)
                    }
                }
                return if (destFile.exists() && destFile.length() > 0L) destFile else null
            } finally {
                try {
                    if (!rotated.isRecycled) rotated.recycle()
                } catch (_: Exception) {}
            }
        } finally {
            if (uri.scheme != "file" && tempSource.exists()) {
                try { tempSource.delete() } catch (_: Exception) {}
            }
        }
    }

    private fun openStream(context: Context, uri: Uri) =
        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            if (f.exists()) FileInputStream(f) else null
        } else {
            context.contentResolver.openInputStream(uri)
        }

    fun copyUriToFile(context: Context, uri: Uri, destFile: File, maxBytes: Long): Long {
        val input = openStream(context, uri) ?: return 0L
        destFile.parentFile?.mkdirs()
        var total = 0L
        input.use { src ->
            FileOutputStream(destFile).use { dst ->
                val buf = ByteArray(BUFFER_SIZE)
                while (true) {
                    val n = src.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) {
                        throw IllegalArgumentException("File exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB).")
                    }
                    dst.write(buf, 0, n)
                }
            }
        }
        return total
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(BUFFER_SIZE)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun extractDurationSeconds(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (ms > 0L) (ms / 1000.0).roundToInt().toLong().coerceAtLeast(1L) else 0L
        } catch (_: Exception) {
            0L
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    fun inspectUri(context: Context, uri: Uri, fallbackType: String): Triple<String, String, Long> {
        var name = when (fallbackType) {
            "image" -> "photo_${System.currentTimeMillis()}.jpg"
            "video" -> "video_${System.currentTimeMillis()}.mp4"
            "voice" -> "voice_${System.currentTimeMillis()}.m4a"
            else -> "document_${System.currentTimeMillis()}.pdf"
        }
        var sizeBytes = 0L

        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            if (f.exists()) {
                name = f.name
                sizeBytes = f.length()
            }
        } else {
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val nIdx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        val sIdx = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        if (nIdx >= 0 && !c.isNull(nIdx)) name = c.getString(nIdx) ?: name
                        if (sIdx >= 0 && !c.isNull(sIdx)) sizeBytes = c.getLong(sIdx).coerceAtLeast(0L)
                    }
                }
            } catch (_: Exception) {
            }
            if (sizeBytes <= 0L) {
                try {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length > 0L) sizeBytes = afd.length
                    }
                } catch (_: Exception) {
                }
            }
        }

        val mime = context.contentResolver.getType(uri) ?: guessMimeFromName(name, fallbackType)
        return Triple(sanitizeFileName(name), mime, sizeBytes)
    }

    private fun guessMimeFromName(name: String, fallbackType: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        val guessed = if (ext.isNotEmpty()) MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) else null
        return guessed ?: when (fallbackType) {
            "image" -> "image/jpeg"
            "video" -> "video/mp4"
            "voice" -> "audio/mp4"
            else -> "application/pdf"
        }
    }

    /**
     * Zero-permission export of an app-private P2P file into public Downloads/Callify on Android 10+,
     * with safe app-external fallback on older APIs.
     */
    fun exportToDownloads(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String?
    ): Result<String> {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return Result.failure(IllegalStateException("Local media file not available on this device."))
        }
        val safeName = sanitizeFileName(fileName)
        val cleanMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, cleanMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Callify")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return Result.failure(IllegalStateException("Could not create Downloads entry."))
                try {
                    resolver.openOutputStream(destUri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out, BUFFER_SIZE) }
                    } ?: throw IllegalStateException("Could not open Downloads output stream.")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(destUri, values, null, null)
                } catch (e: Exception) {
                    try { resolver.delete(destUri, null, null) } catch (_: Exception) {}
                    throw e
                }
                Result.success("Downloads/Callify/$safeName")
            } else {
                val extDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                    "Callify"
                ).apply { mkdirs() }
                val outFile = File(extDir, safeName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output, BUFFER_SIZE) }
                }
                Result.success(outFile.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
