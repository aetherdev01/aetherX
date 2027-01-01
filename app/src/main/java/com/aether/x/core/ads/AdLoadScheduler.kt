package com.aether.x.core.ads

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Mengatur kapan iklan dimuat: satu permintaan pada satu waktu, jeda makin panjang saat gagal
 * (5 detik sampai 10 menit), dan berhenti meminta selama aplikasi di latar belakang.
 */
internal class AdLoadScheduler(
    private val hasAd: () -> Boolean,
    private val load: () -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var retry: Job? = null
    private var loadingSince = 0L
    private var failures = 0

    /** [urgent] = pengguna sedang menunggu iklan ini, jadi jeda coba-ulang dilewati. */
    fun request(urgent: Boolean = false) {
        scope.launch {
            if (hasAd() || isLoading()) return@launch
            if (retry?.isActive == true && !urgent) return@launch
            retry?.cancel()
            start()
        }
    }

    fun onLoaded() {
        scope.launch {
            loadingSince = 0L
            failures = 0
            retry?.cancel()
        }
    }

    fun onFailed() {
        scope.launch {
            loadingSince = 0L
            val wait = (FIRST_RETRY_MS shl failures.coerceAtMost(7)).coerceAtMost(MAX_RETRY_MS)
            failures++
            retry?.cancel()
            retry = launch {
                delay(wait)
                AdForeground.visible.first { it }
                if (!hasAd() && !isLoading()) start()
            }
        }
    }

    private fun start() {
        loadingSince = SystemClock.elapsedRealtime()
        load()
    }

    // SDK yang tidak pernah menjawab tidak boleh mengunci pemuatan selamanya.
    private fun isLoading() =
        loadingSince != 0L && SystemClock.elapsedRealtime() - loadingSince < LOAD_TIMEOUT_MS

    private companion object {
        const val FIRST_RETRY_MS = 5_000L
        const val MAX_RETRY_MS = 600_000L
        const val LOAD_TIMEOUT_MS = 90_000L
    }
}
