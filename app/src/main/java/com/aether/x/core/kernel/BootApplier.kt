package com.aether.x.core.kernel

import android.content.Context
import android.os.SystemClock
import com.aether.x.core.shell.ShellExecutor
import com.aether.x.data.AetherXPreferences
import com.aether.x.data.AppPreferences
import com.aether.x.data.CpuGovernor
import com.aether.x.data.TweakRepository
import kotlinx.coroutines.flow.first

/**
 * Memasang lagi setelan sekali per boot, dengan pengaman bootloop.
 *
 * Sebelum memasang, boot ini ditandai "belum terbukti stabil". Tanda dihapus setelah HP hidup
 * [STABLE_MS] sesudahnya atau saat HP dimatikan secara normal. Kalau pada boot berikutnya tanda
 * itu masih ada, berarti HP mati mendadak: pemulihan dihentikan dan mode aman dinyalakan.
 */
class BootApplier(context: Context) {

    private val store = KernelConfigStore.get(context)
    private val appPreferences = AetherXPreferences(context.applicationContext)
    private val tweaks = TweakRepository()
    private val prefs = context.applicationContext.getSharedPreferences("aetherx_boot", Context.MODE_PRIVATE)
    private var finished = false

    var bootId: String? = null
        private set

    /** true setelah urusan boot selesai, jadi fitur otomatis lain boleh mulai bekerja. */
    val ready: Boolean get() = bootId != null && prefs.getString(KEY_BOOT, null) == bootId

    /** @return true hanya saat pengaman baru saja menghentikan pemulihan. */
    suspend fun tick(executor: ShellExecutor): Boolean {
        if (finished) return false
        val id = bootId ?: tweaks.readBootId(executor)?.also { bootId = it } ?: return false
        val pending = prefs.getString(KEY_PENDING, null)

        if (prefs.getString(KEY_BOOT, null) == id) {
            val stable = SystemClock.elapsedRealtime() - prefs.getLong(KEY_APPLIED_AT, 0L) >= STABLE_MS
            if (pending == null || stable) {
                markStable()
                finished = true
            }
            return false
        }
        if (pending != null) {
            prefs.edit().putString(KEY_BOOT, id).remove(KEY_PENDING).commit()
            store.update { it.copy(applyOnBoot = false, safeMode = true) }
            finished = true
            return true
        }

        val config = store.config.value
        val saved = appPreferences.preferences.first()
        val kernel = config.applyOnBoot && (config.saved.isNotEmpty() || config.zramBytes > 0L)
        if (config.safeMode || (!kernel && !saved.hasBootTweaks())) {
            prefs.edit().putString(KEY_BOOT, id).commit()
            finished = true
            return false
        }
        // Beri waktu layanan vendor menyelesaikan setelannya sendiri.
        if (SystemClock.elapsedRealtime() < SETTLE_MS) return false

        prefs.edit()
            .putString(KEY_BOOT, id)
            .putString(KEY_PENDING, id)
            .putLong(KEY_APPLIED_AT, SystemClock.elapsedRealtime())
            .commit()
        tweaks.applySavedAfterBoot(executor, saved)
        if (kernel) {
            KernelEngine.write(executor, config.saved.map { KernelWrite(it.key, it.value) })
            if (config.zramBytes > 0L) ZramControl.apply(executor, config.zramBytes, config.zramAlgorithm)
        }
        return false
    }

    /** HP dimatikan atau dimulai ulang secara normal. */
    fun markStable() {
        prefs.edit().remove(KEY_PENDING).commit()
    }

    private fun AppPreferences.hasBootTweaks(): Boolean =
        cpuGovernor != CpuGovernor.UNIVERSAL || ramPriorityMode || thermalThrottleOverride || gpuPerformanceMode ||
            ioSchedulerBoost || vmHeapBoost || touchBoostEnabled || dozeDisabled ||
            extraTweaks.any { it.volatile }

    companion object {
        /** Dipanggil sebelum restart yang diminta pengguna, supaya tidak dianggap crash. */
        fun markStable(context: Context) {
            context.applicationContext.getSharedPreferences("aetherx_boot", Context.MODE_PRIVATE)
                .edit().remove(KEY_PENDING).commit()
        }

        private const val KEY_BOOT = "boot_id"
        private const val KEY_PENDING = "pending_boot_id"
        private const val KEY_APPLIED_AT = "applied_at"
        private const val SETTLE_MS = 60_000L
        private const val STABLE_MS = 180_000L
    }
}
