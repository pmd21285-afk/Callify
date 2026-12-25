package com.example.data

import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

object P2pChunkProtocol {
    const val CHANNEL_LABEL = "callify-media"
    const val CHUNK_SIZE_BYTES = 16 * 1024 // 16 KB safe WebRTC SCTP payload
    const val HEADER_BYTES = 4 // Big-endian chunk index
    const val HIGH_WATERMARK_BYTES = 1024 * 1024L // 1 MB backpressure pause threshold
    const val LOW_WATERMARK_BYTES = 256 * 1024L // 256 KB resume threshold

    sealed interface ControlMessage {
        val transferId: String

        data class Meta(
            override val transferId: String,
            val messageId: String,
            val chatId: String,
            val mediaType: String,
            val fileName: String,
            val mimeType: String,
            val sizeBytes: Long,
            val sha256: String,
            val totalChunks: Int
        ) : ControlMessage

        data class Ready(override val transferId: String) : ControlMessage

        data class VerifiedOk(
            override val transferId: String,
            val bytesReceived: Long
        ) : ControlMessage

        data class Done(override val transferId: String) : ControlMessage

        data class Cancel(
            override val transferId: String,
            val reason: String = ""
        ) : ControlMessage

        data class Error(
            override val transferId: String,
            val reason: String
        ) : ControlMessage
    }

    fun totalChunksForSize(sizeBytes: Long): Int {
        if (sizeBytes <= 0L) return 0
        return ((sizeBytes + CHUNK_SIZE_BYTES - 1L) / CHUNK_SIZE_BYTES).toInt()
    }

    fun encodeChunkFrame(chunkIndex: Int, payload: ByteArray, length: Int = payload.size): ByteBuffer {
        require(chunkIndex >= 0) { "chunkIndex must be non-negative" }
        require(length in 1..payload.size) { "length out of bounds" }
        val buffer = ByteBuffer.allocate(HEADER_BYTES + length).order(ByteOrder.BIG_ENDIAN)
        buffer.putInt(chunkIndex)
        buffer.put(payload, 0, length)
        buffer.flip()
        return buffer
    }

    data class DecodedChunk(val chunkIndex: Int, val payload: ByteArray) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is DecodedChunk) return false
            return chunkIndex == other.chunkIndex && payload.contentEquals(other.payload)
        }

        override fun hashCode(): Int = 31 * chunkIndex + payload.contentHashCode()
    }

    fun decodeChunkFrame(rawBuffer: ByteBuffer): DecodedChunk? {
        val dup = rawBuffer.slice().order(ByteOrder.BIG_ENDIAN)
        if (dup.remaining() <= HEADER_BYTES) return null
        val index = dup.int
        if (index < 0) return null
        val payload = ByteArray(dup.remaining())
        dup.get(payload)
        return DecodedChunk(index, payload)
    }

    fun encodeControl(msg: ControlMessage): String {
        val obj = JSONObject()
        when (msg) {
            is ControlMessage.Meta -> {
                obj.put("type", "meta")
                obj.put("transferId", msg.transferId)
                obj.put("messageId", msg.messageId)
                obj.put("chatId", msg.chatId)
                obj.put("mediaType", msg.mediaType)
                obj.put("fileName", msg.fileName)
                obj.put("mimeType", msg.mimeType)
                obj.put("sizeBytes", msg.sizeBytes)
                obj.put("sha256", msg.sha256)
                obj.put("totalChunks", msg.totalChunks)
            }
            is ControlMessage.Ready -> {
                obj.put("type", "ready")
                obj.put("transferId", msg.transferId)
            }
            is ControlMessage.VerifiedOk -> {
                obj.put("type", "verified_ok")
                obj.put("transferId", msg.transferId)
                obj.put("bytesReceived", msg.bytesReceived)
            }
            is ControlMessage.Done -> {
                obj.put("type", "done")
                obj.put("transferId", msg.transferId)
            }
            is ControlMessage.Cancel -> {
                obj.put("type", "cancel")
                obj.put("transferId", msg.transferId)
                obj.put("reason", msg.reason)
            }
            is ControlMessage.Error -> {
                obj.put("type", "error")
                obj.put("transferId", msg.transferId)
                obj.put("reason", msg.reason)
            }
        }
        return obj.toString()
    }

    fun decodeControl(jsonText: String): ControlMessage? {
        return try {
            val obj = JSONObject(jsonText)
            val transferId = obj.optString("transferId", "")
            if (transferId.isBlank()) return null
            when (obj.optString("type")) {
                "meta" -> ControlMessage.Meta(
                    transferId = transferId,
                    messageId = obj.optString("messageId", ""),
                    chatId = obj.optString("chatId", ""),
                    mediaType = obj.optString("mediaType", ""),
                    fileName = obj.optString("fileName", ""),
                    mimeType = obj.optString("mimeType", ""),
                    sizeBytes = obj.optLong("sizeBytes", -1L),
                    sha256 = obj.optString("sha256", ""),
                    totalChunks = obj.optInt("totalChunks", 0)
                )
                "ready" -> ControlMessage.Ready(transferId)
                "verified_ok" -> ControlMessage.VerifiedOk(
                    transferId = transferId,
                    bytesReceived = obj.optLong("bytesReceived", -1L)
                )
                "done" -> ControlMessage.Done(transferId)
                "cancel" -> ControlMessage.Cancel(transferId, obj.optString("reason", ""))
                "error" -> ControlMessage.Error(transferId, obj.optString("reason", "Transfer failed"))
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }
}
