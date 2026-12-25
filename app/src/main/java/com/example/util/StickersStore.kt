package com.example.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream

data class StickerPack(
    val id: String,
    val title: String,
    val icon: String,
    val stickers: List<String>
)

/**
 * Local zero-cost Stickers engine with built-in expressive packs, Recent, Favorites,
 * and user-added custom photo stickers from device gallery.
 */
object StickersStore {
    private const val PREFS = "callify_stickers_prefs"
    private const val KEY_RECENTS = "recent_stickers"
    private const val KEY_FAVORITES = "favorite_stickers"
    private const val KEY_CUSTOM = "custom_sticker_paths"

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    val builtinPacks: List<StickerPack> = listOf(
        StickerPack(
            id = "expressions",
            title = "Moods",
            icon = "😄",
            stickers = listOf("😄", "😍", "😂", "🤣", "😎", "🥳", "🤩", "😭", "😡", "🤔", "😱", "😴", "🥺", "😇", "🤗", "😏")
        ),
        StickerPack(
            id = "greetings",
            title = "Hello",
            icon = "👋",
            stickers = listOf("👋", "🙏", "🤝", "👍", "👎", "👏", "🎉", "🔥", "💯", "✨", "❤️", "🥰", "💪", "✌️", "🫡", "💐")
        ),
        StickerPack(
            id = "vibes",
            title = "Vibes",
            icon = "🚀",
            stickers = listOf("🚀", "⚡", "🎯", "🎵", "🏆", "🌟", "💎", "👑", "🍕", "☕", "🎮", "🌈", "📸", "🎬", "📱", "🌍")
        )
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getRecents(context: Context): List<String> = readList(context, KEY_RECENTS)
    fun getFavorites(context: Context): List<String> = readList(context, KEY_FAVORITES)
    fun getCustomPaths(context: Context): List<String> =
        readList(context, KEY_CUSTOM).filter { File(it).exists() }

    fun recordRecent(context: Context, sticker: String) {
        val updated = (listOf(sticker) + getRecents(context).filterNot { it == sticker }).take(24)
        writeList(context, KEY_RECENTS, updated)
    }

    fun toggleFavorite(context: Context, sticker: String): Boolean {
        val current = getFavorites(context)
        val added = sticker !in current
        val updated = if (added) {
            (listOf(sticker) + current).take(40)
        } else {
            current.filterNot { it == sticker }
        }
        writeList(context, KEY_FAVORITES, updated)
        return added
    }

    fun addCustomSticker(context: Context, uri: Uri): String? {
        return try {
            val dir = File(context.applicationContext.filesDir, "stickers").apply { mkdirs() }
            val dest = File(dir, "stk_${System.currentTimeMillis()}.png")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return null
            val updated = (listOf(dest.absolutePath) + getCustomPaths(context)).take(30)
            writeList(context, KEY_CUSTOM, updated)
            dest.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun removeCustomSticker(context: Context, path: String) {
        runCatching { File(path).delete() }
        val updated = getCustomPaths(context).filterNot { it == path }
        writeList(context, KEY_CUSTOM, updated)
    }

    private fun readList(context: Context, key: String): List<String> {
        val raw = prefs(context).getString(key, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    private fun writeList(context: Context, key: String, items: List<String>) {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        prefs(context).edit().putString(key, arr.toString()).apply()
        _revision.value++
    }
}
