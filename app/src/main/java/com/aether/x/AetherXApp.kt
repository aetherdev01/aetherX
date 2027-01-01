package com.aether.x

import com.aether.x.core.ads.AdForeground
import android.app.Application
import com.aether.x.core.ads.AdBackBlocker
import com.aether.x.core.ads.AdMobInterstitialAdManager
import com.aether.x.core.ads.FallbackInterstitialAdManager
import com.aether.x.core.ads.UnityInterstitialAdManager
import com.aether.x.core.ads.InterstitialAdGate
import com.aether.x.core.ads.InterstitialAdManager
import com.aether.x.core.ads.RewardedAdManager
import com.aether.x.core.ads.UnityRewardedAdManager
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.data.FcmTokenRepository
import com.aether.x.data.DeviceSyncRepository
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.aether.x.core.locale.LocaleManager
import android.content.Context

class AetherXApp : Application() {

    companion object {
        init {
            Shell.setDefaultBuilder(
                Shell.Builder.create()
                    .setFlags(Shell.FLAG_REDIRECT_STDERR)
                    .setTimeout(30)
            )
        }

        val rewardedAdManager: RewardedAdManager by lazy {
            UnityRewardedAdManager(testMode = BuildConfig.DEBUG)
        }

        // Interstitial memakai AdMob sebagai provider utama dan Unity Ads
        // sebagai fallback. Keduanya dipreload sejak aplikasi dibuka.
        val interstitialAdManager: InterstitialAdManager by lazy {
            FallbackInterstitialAdManager(
                adMob = AdMobInterstitialAdManager(testMode = BuildConfig.DEBUG),
                unity = UnityInterstitialAdManager(testMode = BuildConfig.DEBUG),
            )
        }

        val interstitialAdGate: InterstitialAdGate by lazy {
            InterstitialAdGate(interstitialAdManager)
        }

        private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Keep non-blocking startup sync alive after the splash destination is removed. */
        fun launchInAppScope(block: suspend CoroutineScope.() -> Unit) {
            appScope.launch(block = block)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate() {
        super.onCreate()
        // Blokir tombol back selama iklan (AdMob/Unity) tampil.
        AdBackBlocker.install(this)
        AdForeground.install(this)
        PrivilegeManager.init(this)

        FcmTokenRepository.subscribeToDefaultTopics()
        appScope.launch {
            FcmTokenRepository.syncTokenToFirestore(this@AetherXApp)
        }

        appScope.launch {
            val deviceSync = DeviceSyncRepository(this@AetherXApp)
            while (isActive) {
                deviceSync.sync()
                delay(60_000L)
            }
        }
    }
}
