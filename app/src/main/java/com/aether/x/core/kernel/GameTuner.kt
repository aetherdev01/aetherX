package com.aether.x.core.kernel

/**
 * Memilih preset CPU/GPU dari FPS dan suhu selama satu sesi game.
 *
 * Mulai di Performa untuk mempelajari FPS tertinggi game itu. Kalau FPS-nya stabil, turun ke
 * Seimbang supaya HP tidak panas; kalau FPS lalu jatuh, naik lagi dan menunggu lebih lama sebelum
 * mencoba turun. Suhu selalu lebih diutamakan daripada FPS.
 */
class GameTuner {

    var preset: KernelPreset = KernelPreset.PERFORMANCE
        private set

    private var target = 0f
    private var heatSteps = 0
    private var lowStreak = 0
    private var steadyStreak = 0
    private var sinceStepDown = Int.MAX_VALUE
    private var steadyNeeded = FIRST_STEADY
    private var recentBest = 0f
    private var recentCount = 0
    private var heatCooldown = 0

    /** Dipanggil sekali per sampel (sekitar 5 detik). [fps] null atau 0 berarti tidak terbaca atau jeda. */
    fun onSample(fps: Int?, temperatureC: Float?, heatLimitC: Int): KernelPreset {
        updateHeat(temperatureC, heatLimitC)
        if (fps != null && fps > 0) updateFps(fps.toFloat())
        val wanted = if (wantsBalanced) KernelPreset.BALANCED else KernelPreset.PERFORMANCE
        preset = when (heatSteps) {
            0 -> wanted
            1 -> KernelPreset.BALANCED
            else -> KernelPreset.BATTERY_SAVER
        }
        return preset
    }

    private var wantsBalanced = false

    private fun updateHeat(temperature: Float?, limit: Int) {
        if (temperature == null) return
        if (heatCooldown > 0) heatCooldown--
        when {
            temperature >= limit + CRITICAL_GAP -> heatSteps = 2
            temperature >= limit && heatSteps == 0 -> { heatSteps = 1; heatCooldown = HEAT_WAIT }
            // Sudah Seimbang cukup lama tetapi tetap panas.
            temperature >= limit && heatSteps == 1 && heatCooldown == 0 -> heatSteps = 2
            temperature <= limit - COOL_GAP && heatSteps > 0 && heatCooldown == 0 -> { heatSteps--; heatCooldown = HEAT_WAIT }
        }
    }

    private fun updateFps(fps: Float) {
        if (sinceStepDown < Int.MAX_VALUE) sinceStepDown++
        // Selama dibatasi suhu, FPS turun itu wajar dan tidak boleh mengubah hasil belajar.
        if (heatSteps > 0) { lowStreak = 0; steadyStreak = 0; recentCount = 0; recentBest = 0f; return }
        target = maxOf(target, fps)
        if (fps < target * LOW_RATIO) { lowStreak++; steadyStreak = 0 } else { lowStreak = 0; steadyStreak++ }

        if (wantsBalanced) {
            if (lowStreak >= 2) {
                // Turun terlalu cepat: lain kali tunggu lebih lama.
                if (sinceStepDown <= RELAPSE_WINDOW) steadyNeeded = (steadyNeeded * 2).coerceAtMost(MAX_STEADY)
                wantsBalanced = false
                lowStreak = 0
                recentCount = 0
                recentBest = 0f
            }
            return
        }
        // Di Performa pun tidak tercapai: batas game memang segitu (mis. lobi 60, pertandingan 30).
        if (lowStreak > 0) { recentCount++; recentBest = maxOf(recentBest, fps) } else { recentCount = 0; recentBest = 0f }
        if (recentCount >= RELEARN) { target = recentBest; recentCount = 0; recentBest = 0f; lowStreak = 0 }
        if (steadyStreak >= steadyNeeded) {
            wantsBalanced = true
            steadyStreak = 0
            sinceStepDown = 0
        }
    }

    private companion object {
        const val LOW_RATIO = 0.90f
        const val FIRST_STEADY = 6
        const val MAX_STEADY = 96
        const val RELAPSE_WINDOW = 6
        const val RELEARN = 6
        const val CRITICAL_GAP = 3
        const val COOL_GAP = 3
        const val HEAT_WAIT = 12
    }
}
