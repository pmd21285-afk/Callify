package com.example.util

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists user preference for the global touch sound effect in Callify.
 * Default is ON (true) as requested.
 */
object TouchSoundStore {
    private const val PREFS_NAME = "callify_touch_sound_prefs"
    private const val KEY_TOUCH_SOUND = "touch_sound_enabled"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isTouchSoundEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TOUCH_SOUND, true)

    fun setTouchSoundEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_TOUCH_SOUND, enabled).apply()
    }
}
