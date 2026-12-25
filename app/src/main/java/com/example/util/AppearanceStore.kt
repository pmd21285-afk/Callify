package com.example.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

/**
 * Local zero-cost persistence for Theme Mode, Chat Wallpapers (preset + custom gallery photo),
 * per-chat wallpaper overrides, and Story Privacy default.
 */
object AppearanceStore {
    private const val PREFS = "callify_appearance_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_GLOBAL_WALLPAPER = "global_wallpaper"
    private const val KEY_GLOBAL_WALLPAPER_PATH = "global_wallpaper_path"
    private const val KEY_CHAT_WALL_PREFIX = "chat_wall_key_"
    private const val KEY_CHAT_WALL_PATH_PREFIX = "chat_wall_path_"
    private const val KEY_STORY_PRIVACY = "story_privacy_default"

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getThemeMode(context: Context): String =
        prefs(context).getString(KEY_THEME_MODE, "dark") ?: "dark"

    fun setThemeMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode).apply()
        _revision.value++
    }

    fun getStoryPrivacyDefault(context: Context): String =
        prefs(context).getString(KEY_STORY_PRIVACY, "everyone") ?: "everyone"

    fun setStoryPrivacyDefault(context: Context, privacy: String) {
        prefs(context).edit().putString(KEY_STORY_PRIVACY, privacy).apply()
        _revision.value++
    }

    fun getGlobalWallpaperKey(context: Context): String =
        prefs(context).getString(KEY_GLOBAL_WALLPAPER, "default") ?: "default"

    fun getGlobalWallpaperPath(context: Context): String? {
        val p = prefs(context).getString(KEY_GLOBAL_WALLPAPER_PATH, null) ?: return null
        return if (File(p).exists()) p else null
    }

    fun setGlobalWallpaperKey(context: Context, key: String) {
        prefs(context).edit()
            .putString(KEY_GLOBAL_WALLPAPER, key)
            .remove(KEY_GLOBAL_WALLPAPER_PATH)
            .apply()
        _revision.value++
    }

    fun resetGlobalWallpaper(context: Context) {
        getGlobalWallpaperPath(context)?.let { runCatching { File(it).delete() } }
        prefs(context).edit()
            .putString(KEY_GLOBAL_WALLPAPER, "default")
            .remove(KEY_GLOBAL_WALLPAPER_PATH)
            .apply()
        _revision.value++
    }

    fun setGlobalWallpaperImage(context: Context, uri: Uri): String? {
        val saved = copyWallpaperToInternal(context, uri, "global_wallpaper") ?: return null
        prefs(context).edit()
            .putString(KEY_GLOBAL_WALLPAPER, "custom")
            .putString(KEY_GLOBAL_WALLPAPER_PATH, saved)
            .apply()
        _revision.value++
        return saved
    }

    fun getEffectiveWallpaperKey(context: Context, chatId: String, remoteKey: String): String {
        val local = prefs(context).getString(KEY_CHAT_WALL_PREFIX + chatId, null)
        if (!local.isNullOrBlank()) return local
        if (remoteKey.isNotBlank() && remoteKey != "default") return remoteKey
        return getGlobalWallpaperKey(context)
    }

    fun getEffectiveWallpaperPath(context: Context, chatId: String): String? {
        val chatPath = prefs(context).getString(KEY_CHAT_WALL_PATH_PREFIX + chatId, null)
        if (!chatPath.isNullOrBlank() && File(chatPath).exists()) return chatPath
        val localKey = prefs(context).getString(KEY_CHAT_WALL_PREFIX + chatId, null)
        if (!localKey.isNullOrBlank() && localKey != "custom") return null
        return getGlobalWallpaperPath(context)
    }

    fun setChatWallpaperKey(context: Context, chatId: String, key: String) {
        prefs(context).edit()
            .putString(KEY_CHAT_WALL_PREFIX + chatId, key)
            .remove(KEY_CHAT_WALL_PATH_PREFIX + chatId)
            .apply()
        _revision.value++
    }

    fun setChatWallpaperImage(context: Context, chatId: String, uri: Uri): String? {
        val safeName = "chat_${chatId.replace(Regex("[^a-zA-Z0-9_]"), "_")}"
        val saved = copyWallpaperToInternal(context, uri, safeName) ?: return null
        prefs(context).edit()
            .putString(KEY_CHAT_WALL_PREFIX + chatId, "custom")
            .putString(KEY_CHAT_WALL_PATH_PREFIX + chatId, saved)
            .apply()
        _revision.value++
        return saved
    }

    fun resetChatWallpaper(context: Context, chatId: String) {
        prefs(context).getString(KEY_CHAT_WALL_PATH_PREFIX + chatId, null)?.let {
            runCatching { File(it).delete() }
        }
        prefs(context).edit()
            .remove(KEY_CHAT_WALL_PREFIX + chatId)
            .remove(KEY_CHAT_WALL_PATH_PREFIX + chatId)
            .apply()
        _revision.value++
    }

    private fun copyWallpaperToInternal(context: Context, uri: Uri, baseName: String): String? {
        return try {
            val dir = File(context.applicationContext.filesDir, "wallpapers").apply { mkdirs() }
            val dest = File(dir, "${baseName}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            // Clean older copies with the same prefix
            dir.listFiles()?.filter { it.name.startsWith("${baseName}_") && it.absolutePath != dest.absolutePath }
                ?.forEach { runCatching { it.delete() } }
            dest.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
