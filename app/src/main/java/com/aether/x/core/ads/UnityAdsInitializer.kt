package com.aether.x.core.ads

import android.content.Context
import android.util.Log
import com.aether.x.core.security.SecretStrings
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.UnityAds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Unity Ads cukup diinisialisasi sekali untuk rewarded dan interstitial; diulang bila gagal. */
internal object UnityAdsInitializer {
    private const val TAG = "UnityAdsInitializer"

    // Terenkripsi (lihat SecretStrings.kt) supaya tidak muncul plaintext di classes.dex.
    private val GAME_ID: String by lazy {
        SecretStrings.reveal("BloZVjORRRZKCCSHVQsXdIKajPEPAjnhYWS8i7FmY3ihhG4=")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val waiting = mutableListOf<() -> Unit>()
    private var running = false
    private var failures = 0

    fun whenReady(context: Context, testMode: Boolean, onReady: () -> Unit) {
        val app = context.applicationContext
        scope.launch {
            if (UnityAds.isInitialized) {
                onReady()
                return@launch
            }
            waiting += onReady
            if (!running) start(app, testMode)
        }
    }

    private fun start(app: Context, testMode: Boolean) {
        if (GAME_ID.isBlank()) return
        running = true
        UnityAds.initialize(app, GAME_ID, testMode, object : IUnityAdsInitializationListener {
            override fun onInitializationComplete() {
                scope.launch {
                    running = false
                    val ready = waiting.toList()
                    waiting.clear()
                    ready.forEach { it() }
                }
            }

            override fun onInitializationFailed(error: UnityAds.UnityAdsInitializationError?, message: String?) {
                Log.w(TAG, "Unity Ads init gagal: $error / $message")
                scope.launch {
                    delay((10_000L shl failures.coerceAtMost(6)).coerceAtMost(600_000L))
                    failures++
                    AdForeground.visible.first { it }
                    start(app, testMode)
                }
            }
        })
    }
}
