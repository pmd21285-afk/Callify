package com.example.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pinnedChatsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "callify_pinned_chats"
)

class PinnedChatsStore(private val context: Context) {
    private fun keyFor(uid: String) = stringSetPreferencesKey("pinned_chats_$uid")

    fun observePinnedIds(uid: String): Flow<Set<String>> =
        context.pinnedChatsDataStore.data.map { prefs ->
            prefs[keyFor(uid)].orEmpty()
        }

    suspend fun togglePinForChats(uid: String, chatIds: Set<String>): Boolean {
        if (chatIds.isEmpty()) return false
        var nowPinned = false
        context.pinnedChatsDataStore.edit { prefs ->
            val key = keyFor(uid)
            val current = prefs[key].orEmpty().toMutableSet()
            val allAlreadyPinned = chatIds.all { it in current }
            if (allAlreadyPinned) {
                current.removeAll(chatIds)
                nowPinned = false
            } else {
                current.addAll(chatIds)
                nowPinned = true
            }
            prefs[key] = current
        }
        return nowPinned
    }

    suspend fun removePins(uid: String, chatIds: Set<String>) {
        if (chatIds.isEmpty()) return
        context.pinnedChatsDataStore.edit { prefs ->
            val key = keyFor(uid)
            val current = prefs[key].orEmpty().toMutableSet()
            current.removeAll(chatIds)
            prefs[key] = current
        }
    }
}
