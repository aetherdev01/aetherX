package com.aether.x.core.ads

import com.aether.x.core.kernel.ModuleFlasher
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import com.aether.x.core.kernel.KernelTrial
import android.os.SystemClock
import android.content.Context
import android.app.Activity

/**
 * Pengatur kapan interstitial boleh tampil untuk user FREE.
 *
 * Interstitial hanya lewat dua pemicu:
 *  1. [maybeShow]      : setelah aksi tweak/toggle berhasil (titik lama).
 *  2. [onReturnToApp]  : saat user kembali ke app setelah >= [RETURN_AWAY_MILLIS].
 *
 * Semua jalur melewati cooldown yang SAMA ([COOLDOWN_MILLIS], dipakai bersama
 * lintas semua trigger) supaya tidak pernah muncul beruntun, tidak pernah
 * memblokir/menunda aksi user, dan member tidak pernah melihat iklan.
 */
class InterstitialAdGate(
    private val adManager: InterstitialAdManager,
) {

    suspend fun maybeShow(activity: Activity, isMember: Boolean) {
        if (isMember) return

        // Hitung mundur uji coba kernel dan pemasangan modul tidak boleh tertutup iklan.
        if (KernelTrial.active || ModuleFlasher.state.value != null || activity.isFinishing || activity.isDestroyed) return

        if (!adManager.isReady) {
            // Jangan menunda aksi user; minta preload dan pakai di trigger berikutnya.
            adManager.preload()
            return
        }

        val prefs = activity.applicationContext.getSharedPreferences("aetherx_ads", Context.MODE_PRIVATE)
        // Disimpan di disk supaya jeda tetap berlaku walau aplikasi dibuka ulang.
        if (System.currentTimeMillis() - prefs.getLong(KEY_LAST_SHOWN, 0L) in 0 until COOLDOWN_MILLIS) return

        withTimeoutOrNull(RESUME_WAIT_MILLIS) { AdForeground.resumed.first { it === activity } } ?: return
        val now = SystemClock.elapsedRealtime()
        if (showingSince != 0L && now - showingSince < SHOWING_TIMEOUT_MILLIS) return
        showingSince = now

        adManager.show(activity) { result ->
            showingSince = 0L
            // Jangan mengunci cooldown ketika provider gagal atau belum siap.
            if (result is InterstitialAdResult.Shown) {
                prefs.edit().putLong(KEY_LAST_SHOWN, System.currentTimeMillis()).apply()
            } else {
                adManager.preload()
            }
        }
    }

    /** Dipanggil saat app kembali ke foreground; hanya jika sempat ditinggal cukup lama. */
    suspend fun onReturnToApp(activity: Activity, isMember: Boolean, awayMillis: Long) {
        if (isMember) return
        if (awayMillis < RETURN_AWAY_MILLIS) return
        maybeShow(activity, isMember)
    }

    private companion object {

        @Volatile
        private var showingSince: Long = 0L

        const val KEY_LAST_SHOWN = "last_interstitial"
        const val RESUME_WAIT_MILLIS = 2_000L
        const val SHOWING_TIMEOUT_MILLIS = 180_000L

        /** Jeda minimum antar tampilan (dibagi lintas semua trigger). */
        const val COOLDOWN_MILLIS = 60_000L

        /** Minimum lama app di background sebelum "kembali ke app" dihitung. */
        const val RETURN_AWAY_MILLIS = 60_000L
    }
}
