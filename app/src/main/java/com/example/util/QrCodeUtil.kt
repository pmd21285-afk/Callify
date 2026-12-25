package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.security.MessageDigest
import java.security.SecureRandom

data class ParsedCallifyQr(
    val handle: String,
    val token: String = "",
    val sourceScheme: String = "https"
)

/**
 * Real scannable Smart QR code generator, decoder, dual-scheme link validator
 * (callify://u/<name> and https://callify.app/u/<name>), and rotatable SHA-256
 * token helper. Powered offline by Apache 2.0 ZXing core (zero-budget).
 */
object QrCodeUtil {

    const val SMART_LINK_HOST = "callify.app"
    const val CUSTOM_SCHEME = "callify"
    private const val PREFS_NAME = "callify_qr_prefs"
    private const val KEY_TOKEN_PREFIX = "qr_token_"
    private const val TOKEN_CHARS = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val HANDLE_REGEX = Regex("^[a-zA-Z0-9_.-]{2,32}$")
    private val TOKEN_REGEX = Regex("^[a-zA-Z0-9_-]{6,32}$")
    private val secureRandom = SecureRandom()

    fun getOrCreateToken(context: Context, userId: String): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "$KEY_TOKEN_PREFIX$userId"
        val existing = prefs.getString(key, null)
        if (!existing.isNullOrBlank() && isValidToken(existing)) return existing
        return regenerateToken(context, userId)
    }

    fun regenerateToken(context: Context, userId: String): String {
        val token = buildString(14) {
            repeat(14) { append(TOKEN_CHARS[secureRandom.nextInt(TOKEN_CHARS.length)]) }
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("$KEY_TOKEN_PREFIX$userId", token).apply()
        return token
    }

    /**
     * One-way SHA-256 hex hash stored publicly in Firestore `directory/{uid}.qrTokenHash`
     * so the raw rotatable QR connect token is never stored in plain text in the database.
     */
    fun hashToken(rawToken: String): String {
        val trimmed = rawToken.trim()
        if (trimmed.isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(trimmed.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyTokenAgainstHash(rawToken: String, expectedHash: String): Boolean {
        val cleanHash = expectedHash.trim().lowercase()
        if (cleanHash.isBlank()) return true // legacy profile without token hash yet
        if (!isValidToken(rawToken.trim())) return false
        val actual = hashToken(rawToken.trim())
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            cleanHash.toByteArray(Charsets.UTF_8)
        )
    }

    private fun sanitizeHandle(handle: String): String =
        handle.trim().removePrefix("@").lowercase()
            .replace(Regex("[^a-z0-9_.-]"), "")
            .take(32)
            .ifBlank { "user" }

    /**
     * Public HTTPS profile URL without any rotatable token (safe to copy/paste publicly).
     */
    fun buildPublicProfileUrl(handle: String): String =
        "https://$SMART_LINK_HOST/u/${sanitizeHandle(handle)}"

    /**
     * Smart HTTPS QR link that opens the Callify app directly when installed
     * (via Android App Links) or opens the web download landing page otherwise.
     */
    fun buildSmartQrPayload(handle: String, token: String = ""): String {
        val cleanHandle = sanitizeHandle(handle)
        return if (token.isNotBlank() && isValidToken(token)) {
            "https://$SMART_LINK_HOST/u/$cleanHandle?t=$token"
        } else {
            "https://$SMART_LINK_HOST/u/$cleanHandle"
        }
    }

    /**
     * Backward-compatible custom scheme builder (`callify://u/<handle>`).
     */
    fun buildPayload(handle: String, token: String = ""): String {
        val cleanHandle = sanitizeHandle(handle)
        return if (token.isNotBlank() && isValidToken(token)) {
            "$CUSTOM_SCHEME://u/$cleanHandle?t=$token"
        } else {
            "$CUSTOM_SCHEME://u/$cleanHandle"
        }
    }

    fun isValidToken(token: String): Boolean =
        TOKEN_REGEX.matches(token)

    /**
     * Strictly parses and validates BOTH:
     * - `callify://u/<username>[?t=<token>]`
     * - `https://callify.app/u/<username>[?t=<token>]`
     * Rejects all other schemes, hosts, paths, and malformed tokens/usernames.
     */
    fun parseAndValidatePayload(raw: String?): ParsedCallifyQr? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.length > 256) return null

        val customMatch = Regex("^callify://u/([a-zA-Z0-9_.-]{2,32})/?(?:\\?([^#]*))?$")
            .matchEntire(trimmed)
        val httpsMatch = Regex("^https://callify\\.app/u/([a-zA-Z0-9_.-]{2,32})/?(?:\\?([^#]*))?$")
            .matchEntire(trimmed)

        val (match, scheme) = when {
            customMatch != null -> customMatch to "callify"
            httpsMatch != null -> httpsMatch to "https"
            else -> return null
        }

        val handle = match.groupValues[1].lowercase()
        if (!HANDLE_REGEX.matches(handle)) return null

        val query = match.groupValues.getOrNull(2).orEmpty()
        var token = ""
        if (query.isNotBlank()) {
            val pairs = query.split("&").filter { it.isNotBlank() }
            for (pair in pairs) {
                val eq = pair.indexOf('=')
                val key = if (eq >= 0) pair.substring(0, eq) else pair
                val value = if (eq >= 0) pair.substring(eq + 1) else ""
                if (key == "t") {
                    if (!isValidToken(value)) return null
                    token = value
                }
            }
        }
        return ParsedCallifyQr(handle = handle, token = token, sourceScheme = scheme)
    }

    fun encodeMatrix(payload: String, sizePx: Int = 256): BitMatrix {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        return QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    }

    fun generateScannableQrBitmap(
        payload: String,
        sizePx: Int = 720,
        darkColor: Int = AndroidColor.parseColor("#06191F"),
        lightColor: Int = AndroidColor.WHITE
    ): Bitmap {
        val matrix = encodeMatrix(payload, sizePx)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) darkColor else lightColor
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    fun decodeFromBitmap(bitmap: Bitmap): String? {
        return runCatching {
            val scaled = CallifyMediaHelper.scaleDownToMax(bitmap, 1024)
            val w = scaled.width
            val h = scaled.height
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val hints = mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.CHARACTER_SET to "UTF-8"
            )
            MultiFormatReader().decode(binaryBitmap, hints).text
        }.getOrNull()
    }

    fun decodeFromUri(context: Context, uri: Uri): String? {
        val bitmap = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull() ?: return null
        return decodeFromBitmap(bitmap)
    }
}
