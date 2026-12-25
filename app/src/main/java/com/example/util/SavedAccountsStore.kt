package com.example.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SavedAccount(
    val uid: String,
    val email: String,
    val displayName: String,
    val photoUrl: String,
    val phone: String,
    val lastUsedAt: Long
)

/**
 * Local registry of signed-in Callify accounts on this device so users can safely
 * inspect, add, switch between, and remove accounts without losing track of profiles.
 */
object SavedAccountsStore {
    private const val PREFS = "callify_saved_accounts"
    private const val KEY_ACCOUNTS = "accounts_json"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getAccounts(context: Context): List<SavedAccount> {
        val raw = prefs(context).getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val uid = obj.optString("uid")
                if (uid.isBlank()) return@mapNotNull null
                SavedAccount(
                    uid = uid,
                    email = obj.optString("email"),
                    displayName = obj.optString("displayName"),
                    photoUrl = obj.optString("photoUrl"),
                    phone = obj.optString("phone"),
                    lastUsedAt = obj.optLong("lastUsedAt", 0L)
                )
            }.sortedByDescending { it.lastUsedAt }
        }.getOrDefault(emptyList())
    }

    fun upsertAccount(context: Context, account: SavedAccount) {
        if (account.uid.isBlank()) return
        val updated = getAccounts(context)
            .filterNot { it.uid == account.uid }
            .toMutableList()
        updated.add(0, account.copy(lastUsedAt = System.currentTimeMillis()))
        saveList(context, updated.take(8))
    }

    fun removeAccount(context: Context, uid: String) {
        val updated = getAccounts(context).filterNot { it.uid == uid }
        saveList(context, updated)
    }

    private fun saveList(context: Context, list: List<SavedAccount>) {
        val arr = JSONArray()
        list.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("uid", acc.uid)
                    put("email", acc.email)
                    put("displayName", acc.displayName)
                    put("photoUrl", acc.photoUrl)
                    put("phone", acc.phone)
                    put("lastUsedAt", acc.lastUsedAt)
                }
            )
        }
        prefs(context).edit().putString(KEY_ACCOUNTS, arr.toString()).apply()
    }
}
