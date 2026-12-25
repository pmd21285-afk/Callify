package com.example.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.adRewardsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "callify_ad_rewards"
)

data class AdRewardState(
    val rewardCredits: Int = 0,
    val adFreeUntilMillis: Long = 0L
) {
    fun isAdFreeActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        adFreeUntilMillis > nowMillis

    fun remainingAdFreeMinutes(nowMillis: Long = System.currentTimeMillis()): Long {
        val diff = adFreeUntilMillis - nowMillis
        if (diff <= 0L) return 0L
        return (diff + 59_999L) / 60_000L
    }
}

class AdRewardsStore(private val context: Context) {
    private val creditsKey = intPreferencesKey("reward_credits")
    private val adFreeUntilKey = longPreferencesKey("ad_free_until_millis")

    val rewardState: Flow<AdRewardState> = context.adRewardsDataStore.data.map { prefs ->
        AdRewardState(
            rewardCredits = prefs[creditsKey] ?: 0,
            adFreeUntilMillis = prefs[adFreeUntilKey] ?: 0L
        )
    }

    suspend fun grantReward(creditsToAdd: Int = 10, adFreeMinutes: Long = 30L) {
        val now = System.currentTimeMillis()
        val addMillis = adFreeMinutes * 60_000L
        context.adRewardsDataStore.edit { prefs ->
            val currentCredits = prefs[creditsKey] ?: 0
            val currentUntil = prefs[adFreeUntilKey] ?: 0L
            val baseTime = maxOf(currentUntil, now)
            prefs[creditsKey] = currentCredits + creditsToAdd
            prefs[adFreeUntilKey] = baseTime + addMillis
        }
    }
}
