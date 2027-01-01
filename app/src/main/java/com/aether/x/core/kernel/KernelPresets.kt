package com.aether.x.core.kernel

enum class KernelPreset { BATTERY_SAVER, BALANCED, PERFORMANCE }

/** Menyusun tulisan kernel untuk CPU/GPU dari nilai yang benar-benar didukung chipset. */
object KernelPresets {

    fun coreFrequency(core: Int, minKhz: Int?, maxKhz: Int?): List<KernelWrite> {
        val base = "/sys/devices/system/cpu/cpu$core/cpufreq"
        return listOfNotNull(
            maxKhz?.let { KernelWrite("$base/scaling_max_freq", "$it") },
            minKhz?.let { KernelWrite("$base/scaling_min_freq", "$it") },
        )
    }

    fun coreGovernor(core: Int, governor: String): KernelWrite =
        KernelWrite("/sys/devices/system/cpu/cpu$core/cpufreq/scaling_governor", governor)

    fun gpuFrequency(path: String, min: Int?, max: Int?): List<KernelWrite> = listOfNotNull(
        max?.let { KernelWrite("$path/max_freq", "$it") },
        min?.let { KernelWrite("$path/min_freq", "$it") },
    )

    fun gpuGovernor(path: String, governor: String): KernelWrite = KernelWrite("$path/governor", governor)

    fun writes(preset: KernelPreset, cores: List<CpuCoreInfo>, gpu: GpuInfo?): List<KernelWrite> = buildList {
        cores.forEach { core ->
            val freqs = core.availableFrequenciesKhz.sorted()
            if (core.isUnavailable || freqs.isEmpty()) return@forEach
            pickGovernor(core.availableGovernors, preset)?.let { add(coreGovernor(core.coreIndex, it)) }
            val (min, max) = range(freqs, preset)
            addAll(coreFrequency(core.coreIndex, min, max))
        }
        val path = gpu?.devfreqPath
        val freqs = gpu?.availableFrequenciesKhz?.sorted().orEmpty()
        if (gpu != null && path != null && freqs.isNotEmpty()) {
            pickGpuGovernor(gpu.availableGovernors, preset)?.let { add(gpuGovernor(path, it)) }
            val (min, max) = range(freqs, preset)
            addAll(gpuFrequency(path, min, max))
        }
    }

    /**
     * Preset yang cocok dengan keadaan CPU sekarang, null = setelan kustom. Batas minimum hanya
     * dicek untuk Performa karena layanan vendor sering menaikkannya sesaat.
     */
    fun active(cores: List<CpuCoreInfo>): KernelPreset? {
        val usable = cores.filter { !it.isUnavailable && it.availableFrequenciesKhz.isNotEmpty() }
        if (usable.isEmpty()) return null
        return listOf(KernelPreset.PERFORMANCE, KernelPreset.BALANCED, KernelPreset.BATTERY_SAVER).firstOrNull { preset ->
            usable.all { core ->
                val governor = pickGovernor(core.availableGovernors, preset)
                val (min, max) = range(core.availableFrequenciesKhz.sorted(), preset)
                (governor == null || governor == core.currentGovernor) && core.maxFreqKhz == max &&
                    (preset != KernelPreset.PERFORMANCE || core.minFreqKhz == min)
            }
        }
    }

    /**
     * Hemat Baterai memakai governor dinamis + batas frekuensi, bukan "powersave" yang mengunci
     * core di frekuensi terendah. null = biarkan governor yang sedang dipakai.
     */
    private fun pickGovernor(available: List<String>, preset: KernelPreset): String? = when (preset) {
        KernelPreset.PERFORMANCE -> listOf("performance")
        else -> listOf("walt", "schedutil", "sched_pixel", "energy_step", "interactive", "ondemand", "conservative")
    }.firstOrNull { it in available }

    private fun pickGpuGovernor(available: List<String>, preset: KernelPreset): String? = when (preset) {
        KernelPreset.PERFORMANCE -> listOf("performance")
        else -> listOf("msm-adreno-tz", "simple_ondemand", "mali_ondemand")
    }.firstOrNull { it in available }

    private fun range(sorted: List<Int>, preset: KernelPreset): Pair<Int, Int> = when (preset) {
        KernelPreset.PERFORMANCE -> sorted.last() to sorted.last()
        KernelPreset.BALANCED -> sorted.first() to sorted.last()
        KernelPreset.BATTERY_SAVER -> sorted.first() to sorted[(sorted.lastIndex * 0.4).toInt()]
    }
}
