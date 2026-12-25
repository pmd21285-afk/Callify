package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Zero-budget media helper for profile avatars and 24h photo stories.
 *
 * Compresses images into compact JPEG data URIs that fit safely inside Firestore's
 * 1 MiB document limit (Spark Free Plan — no Blaze/Firebase Storage needed),
 * while preserving EXIF orientation and caching avatars locally for instant restart load.
 */
object CallifyMediaHelper {

    const val AVATAR_MAX_DIM_PX = 256
    const val AVATAR_MAX_DATA_URL_LEN = 88_000
    const val STORY_PHOTO_MAX_DIM_PX = 720
    const val STORY_PHOTO_MAX_DATA_URL_LEN = 250_000

    private const val LOCAL_AVATAR_FILE = "callify_self_avatar.jpg"

    // In-memory LRU cache (~6 MB) to prevent re-decoding base64 avatars/photos on every scroll
    private val bitmapCache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun isDataImageUrl(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        return value.startsWith("data:image/jpeg;base64,") ||
            value.startsWith("data:image/png;base64,") ||
            value.startsWith("data:image/webp;base64,")
    }

    fun isRenderableImageRef(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        return isDataImageUrl(value) ||
            value.startsWith("http://") ||
            value.startsWith("https://") ||
            value.startsWith("content://") ||
            value.startsWith("file://")
    }

    fun decodeDataUrlBitmap(dataUrl: String?): Bitmap? {
        if (!isDataImageUrl(dataUrl) || dataUrl!!.length <= 100) return null
        val key = dataUrl
        val cacheKey = "${key.length}_${key.hashCode()}_${key.takeLast(16)}"
        bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
        return try {
            val commaIdx = key.indexOf(',')
            if (commaIdx <= 0) return null
            val b64 = key.substring(commaIdx + 1)
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            bitmapCache.put(cacheKey, bmp)
            bmp
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            bitmapCache.evictAll()
            null
        }
    }

    fun decodeUriWithExif(context: Context, uri: Uri, maxDimPx: Int): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sample = 1
            while ((boundsOpts.outWidth / sample) > maxDimPx * 2 || (boundsOpts.outHeight / sample) > maxDimPx * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotation = readExifRotationDegrees(context, uri)
            val rotated = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                    if (it != raw) raw.recycle()
                }
            } else {
                raw
            }
            scaleDownToMax(rotated, maxDimPx)
        }.getOrNull()
        // Note: runCatching does not catch OutOfMemoryError; handled via caller wrappers below.
    }

    fun centerCropSquare(bitmap: Bitmap, targetSizePx: Int = AVATAR_MAX_DIM_PX, zoom: Float = 1f): Bitmap {
        val safeZoom = zoom.coerceIn(1f, 3f)
        val baseSide = min(bitmap.width, bitmap.height)
        val cropSide = (baseSide / safeZoom).toInt().coerceIn(1, baseSide)
        val left = ((bitmap.width - cropSide) / 2).coerceAtLeast(0)
        val top = ((bitmap.height - cropSide) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(bitmap, left, top, cropSide, cropSide)
        val finalDim = min(cropSide, targetSizePx)
        return if (cropped.width != finalDim || cropped.height != finalDim) {
            Bitmap.createScaledBitmap(cropped, finalDim, finalDim, true).also {
                if (it != cropped) cropped.recycle()
            }
        } else {
            cropped
        }
    }

    fun scaleDownToMax(bitmap: Bitmap, maxDimPx: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDimPx) return bitmap
        val ratio = maxDimPx.toFloat() / maxSide.toFloat()
        val dstW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val dstH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, dstW, dstH, true).also {
            if (it != bitmap) bitmap.recycle()
        }
    }

    fun compressBitmapToDataUrl(
        bitmap: Bitmap,
        maxDataUrlLen: Int,
        initialQuality: Int = 78
    ): String? {
        var current = bitmap
        var quality = initialQuality.coerceIn(35, 92)
        val stream = ByteArrayOutputStream()
        for (attempt in 0 until 8) {
            stream.reset()
            current.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            val b64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
            val dataUrl = "data:image/jpeg;base64,$b64"
            if (dataUrl.length <= maxDataUrlLen) {
                return dataUrl
            }
            if (quality > 42) {
                quality -= 10
            } else {
                val nextW = (current.width * 0.8f).toInt().coerceAtLeast(120)
                val nextH = (current.height * 0.8f).toInt().coerceAtLeast(120)
                current = Bitmap.createScaledBitmap(current, nextW, nextH, true)
            }
        }
        return null
    }

    fun compressAvatarDataUrl(context: Context, uri: Uri, zoom: Float = 1f): String? {
        return try {
            val decoded = decodeUriWithExif(context, uri, AVATAR_MAX_DIM_PX * 2) ?: return null
            val cropped = centerCropSquare(decoded, AVATAR_MAX_DIM_PX, zoom)
            compressBitmapToDataUrl(cropped, AVATAR_MAX_DATA_URL_LEN, initialQuality = 78)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun compressAvatarBitmapToDataUrl(bitmap: Bitmap, zoom: Float = 1f): String? {
        return try {
            val cropped = centerCropSquare(bitmap, AVATAR_MAX_DIM_PX, zoom)
            compressBitmapToDataUrl(cropped, AVATAR_MAX_DATA_URL_LEN, initialQuality = 78)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun compressStoryPhotoDataUrl(context: Context, uri: Uri): String? {
        return try {
            val decoded = decodeUriWithExif(context, uri, STORY_PHOTO_MAX_DIM_PX) ?: return null
            compressBitmapToDataUrl(decoded, STORY_PHOTO_MAX_DATA_URL_LEN, initialQuality = 68)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun compressStoryBitmapToDataUrl(bitmap: Bitmap): String? {
        return try {
            val scaled = scaleDownToMax(bitmap, STORY_PHOTO_MAX_DIM_PX)
            compressBitmapToDataUrl(scaled, STORY_PHOTO_MAX_DATA_URL_LEN, initialQuality = 68)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /**
     * Extracts a compact JPEG preview frame and duration from a selected local video
     * using zero-cost Android [MediaMetadataRetriever]. Keeps Firestore usage safely
     * under 250 KB (no Firebase Storage / Blaze required).
     */
    fun extractVideoThumbnailDataUrl(context: Context, uri: Uri): Pair<String, Long>? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L) ?: 0L
            val frameTimeUs = if (durationMs > 1000L) 500_000L else 0L
            val rawFrame = retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
                ?: return null
            val scaled = scaleDownToMax(rawFrame, STORY_PHOTO_MAX_DIM_PX)
            val dataUrl = compressBitmapToDataUrl(scaled, 180_000, initialQuality = 64) ?: return null
            Pair(dataUrl, (durationMs / 1000L).coerceAtLeast(0L))
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    fun saveBitmapToTempJpeg(context: Context, bitmap: Bitmap, prefix: String = "callify_cap"): Uri? {
        return runCatching {
            val file = File(context.cacheDir, "${prefix}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            Uri.fromFile(file)
        }.getOrNull()
    }

    private fun scopedAvatarFileName(userId: String): String {
        val safeUid = userId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64).ifBlank { "default" }
        return "callify_avatar_$safeUid.jpg"
    }

    fun cacheSelfAvatarDataUrl(context: Context, dataUrl: String, userId: String = "") {
        runCatching {
            val comma = dataUrl.indexOf(',')
            if (comma <= 0) return
            val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
            val targetName = if (userId.isNotBlank()) scopedAvatarFileName(userId) else LOCAL_AVATAR_FILE
            File(context.filesDir, targetName).writeBytes(bytes)
        }
    }

    fun loadCachedSelfAvatarFile(context: Context, userId: String = ""): File? {
        val targetName = if (userId.isNotBlank()) scopedAvatarFileName(userId) else LOCAL_AVATAR_FILE
        val f = File(context.filesDir, targetName)
        return if (f.exists() && f.length() > 0L) f else null
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }
}
