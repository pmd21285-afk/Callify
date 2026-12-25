package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.example.R
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class RewardedAdManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val adUnitId: String = appContext.getString(R.string.admob_rewarded_unit_id)

    private var rewardedAd: RewardedAd? = null

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    fun loadAd() {
        if (_isLoading.value || rewardedAd != null) return
        _isLoading.value = true
        try {
            val request = AdRequest.Builder().build()
            RewardedAd.load(
                appContext,
                adUnitId,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        _isLoading.value = false
                        _isReady.value = true
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        rewardedAd = null
                        _isLoading.value = false
                        _isReady.value = false
                    }
                }
            )
        } catch (_: Exception) {
            rewardedAd = null
            _isLoading.value = false
            _isReady.value = false
        }
    }

    fun showAd(
        activity: Activity,
        onRewardEarned: (amount: Int, type: String) -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null) {
            loadAd()
            onUnavailable("Rewarded ad is loading. Please try again in a moment.")
            return
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                _isReady.value = false
                loadAd()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                _isReady.value = false
                onUnavailable("Unable to display ad right now.")
                loadAd()
            }
        }

        ad.show(activity) { rewardItem ->
            onRewardEarned(rewardItem.amount, rewardItem.type)
        }
    }
}
