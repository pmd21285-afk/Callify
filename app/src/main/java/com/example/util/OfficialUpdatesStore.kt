package com.example.util

import android.content.Context

/**
 * Persists seen Official Update IDs per Firebase UID so the Chats Dashboard
 * accurately shows a "NEW" indicator without duplicate badges across restarts.
 */
object OfficialUpdatesStore {
    private const val PREFS = "callify_official_updates_seen"

    private fun key(userId: String): String = "seen_${userId.ifBlank { "anon" }}"

    fun getSeenIds(context: Context, userId: String): Set<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getStringSet(key(userId), emptySet()).orEmpty().toSet()
    }

    fun markSeen(context: Context, userId: String, updateId: String) {
        if (updateId.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = getSeenIds(context, userId).toMutableSet()
        if (current.add(updateId)) {
            prefs.edit().putStringSet(key(userId), current.take(200).toSet()).apply()
        }
    }

    fun markAllSeen(context: Context, userId: String, updateIds: Collection<String>) {
        if (updateIds.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = getSeenIds(context, userId).toMutableSet()
        if (current.addAll(updateIds.filter { it.isNotBlank() })) {
            prefs.edit().putStringSet(key(userId), current.take(200).toSet()).apply()
        }
    }
}
