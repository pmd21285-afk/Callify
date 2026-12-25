package com.example.util

import java.security.MessageDigest

object CallifyCrypto {
    /**
     * Derives a deterministic SHA-256 safety number fingerprint for a conversation
     * from the sorted participant UIDs so both participants can verify the chat identity.
     */
    fun safetyNumber(memberUids: List<String>): String {
        val seed = memberUids.sorted().joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        return digest.take(12)
            .joinToString("") { "%02d".format((it.toInt() and 0xFF) % 100) }
            .chunked(4)
            .joinToString(" ")
    }
}
