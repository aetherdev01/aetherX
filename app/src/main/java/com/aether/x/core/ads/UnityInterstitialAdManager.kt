package com.aether.x.core.ads

import android.content.Context
import android.app.Activity
import android.util.Log
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions
import com.aether.x.core.security.SecretStrings
import com.aether.x.core.locale.str
import com.aether.x.R

class UnityInterstitialAdManager(private val testMode: Boolean) : InterstitialAdManager {

    private companion object {
        const val TAG = "UnityInterstitialAdManager"

        // Terenkripsi (lihat SecretStrings.kt), digenerate lewat tools/encode_secret.py.
        val PLACEMENT_ID: String by lazy {
            SecretStrings.reveal("h/Inr3oXDoyhEHq3xrj57+stRUb1yr/9EQSFCBPj3pSfCoZn+hRLVGLWAnmDc/aC")
        }
    }

    @Volatile
    private var initialized = false

    @Volatile
    private var loaded = false

    private val scheduler = AdLoadScheduler(hasAd = { loaded }, load = ::requestLoad)

    override val isReady: Boolean get() = loaded

    fun initialize(context: Context) {
        if (initialized) return
        UnityAdsInitializer.whenReady(context, testMode) {
            initialized = true
            preload()
        }
    }

    override fun preload() {
        if (initialized && PLACEMENT_ID.isNotBlank()) scheduler.request()
    }

    private fun requestLoad() {
        UnityAds.load(PLACEMENT_ID, object : IUnityAdsLoadListener {
            override fun onUnityAdsAdLoaded(placementId: String?) {
                loaded = true
                scheduler.onLoaded()
            }

            override fun onUnityAdsFailedToLoad(
                placementId: String?,
                error: UnityAds.UnityAdsLoadError?,
                message: String?,
            ) {
                loaded = false
                Log.w(TAG, "Gagal memuat interstitial ad: $error / $message")
                scheduler.onFailed()
            }
        })
    }

    override fun show(activity: Activity, onResult: (InterstitialAdResult) -> Unit) {
        if (!initialized) {
            onResult(InterstitialAdResult.Failed(str(R.string.unity_interstitial_ad_manager_unity_ads_belum_siap_init)))
            return
        }
        if (!loaded) {
            onResult(InterstitialAdResult.NotReady)
            return
        }

        loaded = false

        UnityAds.show(activity, PLACEMENT_ID, UnityAdsShowOptions(), object : IUnityAdsShowListener {
            override fun onUnityAdsShowFailure(
                placementId: String?,
                error: UnityAds.UnityAdsShowError?,
                message: String?,
            ) {
                onResult(InterstitialAdResult.Failed(message ?: error?.name.orEmpty()))
                preload()
            }

            override fun onUnityAdsShowStart(placementId: String?) = Unit

            override fun onUnityAdsShowClick(placementId: String?) = Unit

            override fun onUnityAdsShowComplete(
                placementId: String?,
                state: UnityAds.UnityAdsShowCompletionState?,
            ) {

                onResult(InterstitialAdResult.Shown)
                preload()
            }
        })
    }
}
