package com.example.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class PendingOfflineMedia(
    val messageId: String,
    val chatId: String,
    val transferId: String,
    val localFilePath: String,
    val relativeStoragePath: String,
    val mediaType: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val durationSec: Long,
    val recipientUids: List<String>,
    val retryCount: Int = 0,
    val lastAttemptAtMs: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * Durable, zero-cost device-local queue for outgoing Image, Video, Voice, and Document messages
 * when the receiver is offline or network drops mid-transfer.
 *
 * - Strictly deduplicated by [messageId] so the same message is never queued or sent twice.
 * - Survives app closure and phone restarts.
 * - Uses exponential backoff so weak networks do not hammer signaling or drain battery.
 */
object OfflineMediaQueueStore {
    private const val PREFS = "callify_offline_media_queue"
    private const val KEY_ITEMS = "pending_items_json"
    const val MAX_AUTO_RETRIES = 12
    private const val MAX_QUEUE_SIZE = 50

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun getAll(context: Context): List<PendingOfflineMedia> {
        val raw = prefs(context).getString(KEY_ITEMS, null) ?: return emptyList()
        return parseJsonList(raw).sortedBy { it.createdAtMs }
    }

    @Synchronized
    fun enqueue(context: Context, item: PendingOfflineMedia) {
        if (item.messageId.isBlank() || item.chatId.isBlank()) return
        val existing = getAll(context).firstOrNull { it.messageId == item.messageId }
        val merged = if (existing != null) {
            item.copy(
                retryCount = maxOf(existing.retryCount, item.retryCount),
                createdAtMs = existing.createdAtMs
            )
        } else {
            item
        }
        val updated = (getAll(context).filterNot { it.messageId == item.messageId } + merged)
            .sortedBy { it.createdAtMs }
            .takeLast(MAX_QUEUE_SIZE)
        save(context, updated)
    }

    @Synchronized
    fun markAttempt(context: Context, messageId: String, nowMs: Long = System.currentTimeMillis()) {
        val updated = getAll(context).map { item ->
            if (item.messageId == messageId) {
                item.copy(retryCount = item.retryCount + 1, lastAttemptAtMs = nowMs)
            } else {
                item
            }
        }
        save(context, updated)
    }

    @Synchronized
    fun remove(context: Context, messageId: String) {
        val updated = getAll(context).filterNot { it.messageId == messageId }
        save(context, updated)
    }

    @Synchronized
    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_ITEMS).apply()
    }

    fun backoffDelayMs(retryCount: Int): Long = when {
        retryCount <= 0 -> 0L
        retryCount == 1 -> 10_000L
        retryCount == 2 -> 25_000L
        retryCount == 3 -> 60_000L
        retryCount == 4 -> 120_000L
        else -> 300_000L
    }

    /**
     * Pure predicate (unit-testable) determining if a queued media message should automatically
     * retry right now given online peers and exponential backoff timing.
     */
    fun isEligibleForAutoRetry(
        item: PendingOfflineMedia,
        onlineUserIds: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
        checkFileExists: Boolean = true
    ): Boolean {
        if (item.retryCount >= MAX_AUTO_RETRIES) return false
        if (item.recipientUids.isEmpty()) return false
        if (item.recipientUids.none { it in onlineUserIds }) return false
        val delayNeeded = backoffDelayMs(item.retryCount)
        if (item.lastAttemptAtMs > 0L && (nowMs - item.lastAttemptAtMs) < delayNeeded) return false
        if (checkFileExists) {
            val file = File(item.localFilePath)
            if (!file.exists() || file.length() <= 0L) return false
        }
        return true
    }

    internal fun serializeList(items: List<PendingOfflineMedia>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("messageId", item.messageId)
                    put("chatId", item.chatId)
                    put("transferId", item.transferId)
                    put("localFilePath", item.localFilePath)
                    put("relativeStoragePath", item.relativeStoragePath)
                    put("mediaType", item.mediaType)
                    put("fileName", item.fileName)
                    put("mimeType", item.mimeType)
                    put("sizeBytes", item.sizeBytes)
                    put("sha256Hex", item.sha256Hex)
                    put("durationSec", item.durationSec)
                    put("recipientUids", JSONArray(item.recipientUids))
                    put("retryCount", item.retryCount)
                    put("lastAttemptAtMs", item.lastAttemptAtMs)
                    put("createdAtMs", item.createdAtMs)
                }
            )
        }
        return arr.toString()
    }

    internal fun parseJsonList(raw: String): List<PendingOfflineMedia> {
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val msgId = obj.optString("messageId")
                val chatId = obj.optString("chatId")
                if (msgId.isBlank() || chatId.isBlank()) return@mapNotNull null
                val recArr = obj.optJSONArray("recipientUids")
                val recipients = if (recArr != null) {
                    (0 until recArr.length()).mapNotNull { recArr.optString(it).takeIf { s -> s.isNotBlank() } }
                } else emptyList()
                PendingOfflineMedia(
                    messageId = msgId,
                    chatId = chatId,
                    transferId = obj.optString("transferId"),
                    localFilePath = obj.optString("localFilePath"),
                    relativeStoragePath = obj.optString("relativeStoragePath"),
                    mediaType = obj.optString("mediaType"),
                    fileName = obj.optString("fileName"),
                    mimeType = obj.optString("mimeType"),
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    sha256Hex = obj.optString("sha256Hex"),
                    durationSec = obj.optLong("durationSec", 0L),
                    recipientUids = recipients,
                    retryCount = obj.optInt("retryCount", 0),
                    lastAttemptAtMs = obj.optLong("lastAttemptAtMs", 0L),
                    createdAtMs = obj.optLong("createdAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, items: List<PendingOfflineMedia>) {
        prefs(context).edit().putString(KEY_ITEMS, serializeList(items)).apply()
    }
}
