package com.example.util

import android.content.Context
import com.example.data.Chat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight, zero-cost local unread tracker backed by SharedPreferences.
 * Stores per-chat `lastReadAtMs` and per-chat exact incoming unread counts observed
 * while the app is open, scoped per signed-in Callify user UID.
 */
class UnreadTracker(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var activeUid: String = ""

    private val _lastReadByChat = MutableStateFlow<Map<String, Long>>(emptyMap())
    val lastReadByChat: StateFlow<Map<String, Long>> = _lastReadByChat.asStateFlow()

    fun loadForUser(uid: String) {
        if (uid.isBlank()) {
            activeUid = ""
            _lastReadByChat.value = emptyMap()
            return
        }
        if (activeUid == uid && _lastReadByChat.value.isNotEmpty()) return
        activeUid = uid
        val prefix = keyPrefix(uid)
        val map = mutableMapOf<String, Long>()
        prefs.all.forEach { (k, v) ->
            if (k.startsWith(prefix) && v is Long) {
                map[k.removePrefix(prefix)] = v
            }
        }
        _lastReadByChat.value = map
    }

    fun markChatRead(uid: String, chatId: String, timestampMs: Long = System.currentTimeMillis()) {
        if (uid.isBlank() || chatId.isBlank()) return
        if (activeUid != uid) loadForUser(uid)
        val current = _lastReadByChat.value[chatId] ?: 0L
        val nextMs = maxOf(current, timestampMs)
        prefs.edit().putLong("${keyPrefix(uid)}$chatId", nextMs).apply()
        _lastReadByChat.value = _lastReadByChat.value + (chatId to nextMs)
    }

    fun markAllRead(uid: String, chats: List<Chat>, timestampMs: Long = System.currentTimeMillis()) {
        if (uid.isBlank()) return
        if (activeUid != uid) loadForUser(uid)
        val editor = prefs.edit()
        val updated = _lastReadByChat.value.toMutableMap()
        val prefix = keyPrefix(uid)
        chats.forEach { chat ->
            val chatMsgMs = (chat.lastMessageAt ?: chat.updatedAt)?.toDate()?.time ?: 0L
            val nextMs = maxOf(updated[chat.id] ?: 0L, chatMsgMs, timestampMs)
            editor.putLong("$prefix${chat.id}", nextMs)
            updated[chat.id] = nextMs
        }
        editor.apply()
        _lastReadByChat.value = updated
    }

    fun clear() {
        activeUid = ""
        _lastReadByChat.value = emptyMap()
    }

    private fun keyPrefix(uid: String): String = "read_${uid}_"

    companion object {
        private const val PREFS_NAME = "callify_unread_prefs"

        /**
         * Returns whether a chat has unread incoming activity relative to [lastReadMs].
         */
        fun isChatUnread(
            chat: Chat,
            currentUserId: String,
            lastReadMs: Long
        ): Boolean {
            if (currentUserId.isBlank()) return false
            if (currentUserId in chat.archivedBy) return false
            if (chat.lastMessageSenderId.isBlank() || chat.lastMessageSenderId == currentUserId) return false
            val msgMs = (chat.lastMessageAt ?: chat.updatedAt)?.toDate()?.time ?: return false
            return msgMs > lastReadMs
        }

        /**
         * Counts total non-archived chats that currently have unread incoming messages.
         */
        fun countUnreadChats(
            chats: List<Chat>,
            currentUserId: String,
            lastReadMap: Map<String, Long>
        ): Int {
            return chats.count { chat ->
                isChatUnread(chat, currentUserId, lastReadMap[chat.id] ?: 0L)
            }
        }
    }
}
