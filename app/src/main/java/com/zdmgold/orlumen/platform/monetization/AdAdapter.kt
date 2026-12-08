package com.zdmgold.orlumen.platform.monetization

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.zdmgold.orlumen.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val TAG = "AdAdapter"

/** What the ads SDK is doing right now, shown on the Diagnostics screen. */
data class AdStatus(
    val sdkStarted: Boolean = false,
    val banner: String = "Not requested",
    val interstitial: String = "Not requested"
)

/**
 * Thin wrapper over the Google Mobile Ads SDK. Nothing here loads until consent allows ads, and a
 * failed banner is reported to the caller so the slot can collapse to zero height.
 */
@Singleton
class AdAdapter @Inject constructor(@ApplicationContext private val context: Context) {
    private val initialized = AtomicBoolean(false)
    private val loading = AtomicBoolean(false)
    private var interstitial: InterstitialAd? = null
    private val statusFlow = MutableStateFlow(AdStatus())
    val status: StateFlow<AdStatus> = statusFlow.asStateFlow()

    fun initialize(canRequestAds: Boolean) {
        if (canRequestAds && initialized.compareAndSet(false, true)) {
            statusFlow.update { it.copy(sdkStarted = true) }
            MobileAds.initialize(context) {}
            loadInterstitial()
        }
    }

    fun createBanner(viewContext: Context, widthDp: Int, onResult: (loaded: Boolean) -> Unit): AdView =
        AdView(viewContext).apply {
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(viewContext, widthDp))
            adUnitId = BuildConfig.ADMOB_BANNER_ID
            statusFlow.update { it.copy(banner = "Loading") }
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    statusFlow.update { it.copy(banner = "Loaded") }
                    onResult(true)
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Banner failed to load: ${error.code} ${error.message}")
                    statusFlow.update { it.copy(banner = "Failed (code ${error.code}): ${error.message}") }
                    onResult(false)
                }
            }
            loadAd(AdRequest.Builder().build())
        }

    /**
     * Starts showing the preloaded interstitial and returns whether there was one to show. [onResult] says whether it
     * really appeared. The frequency rules live in [com.zdmgold.orlumen.core.ads.AdActionCoordinator].
     */
    fun showInterstitial(activity: Activity, onResult: (Boolean) -> Unit): Boolean {
        val ad = interstitial ?: return false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                onResult(true)
            }

            override fun onAdDismissedFullScreenContent() {
                requestInterstitialLoad()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                onResult(false)
                requestInterstitialLoad()
            }
        }
        interstitial = null
        ad.show(activity)
        return true
    }

    /** Loads the next interstitial unless one is ready or already loading. */
    fun requestInterstitialLoad() {
        if (initialized.get() && interstitial == null) loadInterstitial()
    }

    private fun loadInterstitial() {
        if (!loading.compareAndSet(false, true)) return
        InterstitialAd.load(
            context,
            BuildConfig.ADMOB_INTERSTITIAL_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    loading.set(false)
                    interstitial = ad
                    statusFlow.update { it.copy(interstitial = "Ready") }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading.set(false)
                    interstitial = null
                    Log.w(TAG, "Interstitial failed to load: ${error.code} ${error.message}")
                    statusFlow.update { it.copy(interstitial = "Failed (code ${error.code}): ${error.message}") }
                }
            }
        )
    }
}
