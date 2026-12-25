package com.example.ui.components

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.i18n.LocalCallifyStrings
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView

/**
 * Policy-compliant anchored Banner Ad container separated from navigation controls.
 * Collapses gracefully if offline or no fill.
 */
@Composable
fun CallifyBannerAd(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val adUnitId = remember(context) { context.getString(R.string.admob_banner_unit_id) }
    var isLoaded by remember { mutableStateOf(false) }

    val adView = remember(context, adUnitId) {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            this.adUnitId = adUnitId
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    isLoaded = true
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    isLoaded = false
                }
            }
            try {
                loadAd(AdRequest.Builder().build())
            } catch (_: Exception) {
                isLoaded = false
            }
        }
    }

    DisposableEffect(lifecycleOwner, adView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> adView.resume()
                Lifecycle.Event.ON_PAUSE -> adView.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            adView.destroy()
        }
    }

    AnimatedVisibility(visible = isLoaded) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = modifier
                .fillMaxWidth()
                .testTag("callify_banner_ad")
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f),
                    modifier = Modifier.align(Alignment.TopCenter)
                )
                AndroidView(
                    factory = { adView },
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Material 3 styled Native Advanced Ad card with prominent "Ad" badge,
 * icon, headline, body text, optional MediaView, and Call-To-Action button.
 */
@Composable
fun CallifyNativeAdCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalCallifyStrings.current
    val adUnitId = remember(context) { context.getString(R.string.admob_native_unit_id) }
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }

    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow.toArgb()
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val primaryColor = MaterialTheme.colorScheme.primary.toArgb()
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary.toArgb()
    val primaryContainerColor = MaterialTheme.colorScheme.primaryContainer.toArgb()
    val onPrimaryContainerColor = MaterialTheme.colorScheme.onPrimaryContainer.toArgb()

    DisposableEffect(context, adUnitId) {
        var activeAd: NativeAd? = null
        var disposed = false

        try {
            val adLoader = AdLoader.Builder(context, adUnitId)
                .forNativeAd { loaded ->
                    if (disposed) {
                        loaded.destroy()
                        return@forNativeAd
                    }
                    activeAd?.destroy()
                    activeAd = loaded
                    nativeAd = loaded
                }
                .withAdListener(object : AdListener() {
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        if (!disposed) {
                            nativeAd = null
                        }
                    }
                })
                .withNativeAdOptions(
                    NativeAdOptions.Builder()
                        .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                        .build()
                )
                .build()

            adLoader.loadAd(AdRequest.Builder().build())
        } catch (_: Exception) {
            nativeAd = null
        }

        onDispose {
            disposed = true
            activeAd?.destroy()
            nativeAd = null
        }
    }

    val currentAd = nativeAd ?: return

    Surface(
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("callify_native_ad_card")
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                val density = ctx.resources.displayMetrics.density
                fun dp(v: Int): Int = (v * density).toInt()

                val adView = NativeAdView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    setBackgroundColor(surfaceColor)
                }

                val root = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }

                val header = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }

                val iconView = ImageView(ctx).apply {
                    id = View.generateViewId()
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                        marginEnd = dp(10)
                    }
                }

                val titleColumn = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                    )
                }

                val badgeAndAdvertiser = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val adBadgeView = TextView(ctx).apply {
                    text = strings.adBadge
                    textSize = 10f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(onPrimaryContainerColor)
                    setPadding(dp(6), dp(2), dp(6), dp(2))
                    background = GradientDrawable().apply {
                        setColor(primaryContainerColor)
                        cornerRadius = dp(6).toFloat()
                    }
                }

                val advertiserView = TextView(ctx).apply {
                    id = View.generateViewId()
                    textSize = 11f
                    setTextColor(onSurfaceVariantColor)
                    setPadding(dp(6), 0, dp(24), 0)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }

                badgeAndAdvertiser.addView(adBadgeView)
                badgeAndAdvertiser.addView(advertiserView)

                val headlineView = TextView(ctx).apply {
                    id = View.generateViewId()
                    textSize = 15f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(onSurfaceColor)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(2), dp(24), 0)
                }

                titleColumn.addView(badgeAndAdvertiser)
                titleColumn.addView(headlineView)

                header.addView(iconView)
                header.addView(titleColumn)

                val bodyView = TextView(ctx).apply {
                    id = View.generateViewId()
                    textSize = 13f
                    setTextColor(onSurfaceVariantColor)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dp(8)
                    }
                }

                val mediaView = MediaView(ctx).apply {
                    id = View.generateViewId()
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(150)
                    ).apply {
                        topMargin = dp(8)
                    }
                }

                val ctaButton = Button(ctx).apply {
                    id = View.generateViewId()
                    isAllCaps = false
                    textSize = 13f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(onPrimaryColor)
                    minHeight = dp(48)
                    background = GradientDrawable().apply {
                        setColor(primaryColor)
                        cornerRadius = dp(24).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dp(10)
                    }
                }

                root.addView(header)
                root.addView(bodyView)
                root.addView(mediaView)
                root.addView(ctaButton)
                adView.addView(root)

                adView.iconView = iconView
                adView.advertiserView = advertiserView
                adView.headlineView = headlineView
                adView.bodyView = bodyView
                adView.mediaView = mediaView
                adView.callToActionView = ctaButton

                adView.tag = NativeViewRefs(iconView, advertiserView, headlineView, bodyView, mediaView, ctaButton)
                adView
            },
            update = { adView ->
                val refs = adView.tag as? NativeViewRefs ?: return@AndroidView
                refs.headline.text = currentAd.headline ?: ""
                refs.body.text = currentAd.body ?: ""
                refs.body.visibility = if (currentAd.body.isNullOrBlank()) View.GONE else View.VISIBLE
                refs.advertiser.text = currentAd.advertiser ?: ""
                refs.advertiser.visibility = if (currentAd.advertiser.isNullOrBlank()) View.GONE else View.VISIBLE

                val icon = currentAd.icon?.drawable
                if (icon != null) {
                    refs.icon.setImageDrawable(icon)
                    refs.icon.visibility = View.VISIBLE
                } else {
                    refs.icon.visibility = View.GONE
                }

                val mediaContent = currentAd.mediaContent
                if (mediaContent != null && (mediaContent.hasVideoContent() || mediaContent.mainImage != null)) {
                    refs.media.mediaContent = mediaContent
                    refs.media.visibility = View.VISIBLE
                } else {
                    refs.media.visibility = View.GONE
                }

                val cta = currentAd.callToAction
                if (!cta.isNullOrBlank()) {
                    refs.cta.text = cta
                    refs.cta.visibility = View.VISIBLE
                } else {
                    refs.cta.visibility = View.GONE
                }

                adView.setNativeAd(currentAd)
            }
        )
    }
}

private data class NativeViewRefs(
    val icon: ImageView,
    val advertiser: TextView,
    val headline: TextView,
    val body: TextView,
    val media: MediaView,
    val cta: Button
)
