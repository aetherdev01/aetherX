package com.aether.x.core.kernel

import android.content.Context
import android.os.PowerManager
import com.aether.x.core.shell.ShellExecutor

/**
 * Mengganti preset CPU/GPU sesuai keadaan. Urutan prioritas: suhu tinggi, baterai rendah,
 * layar mati, lalu mengisi daya. Selama game berjalan, [GameTuner] yang menentukan kecuali baterai rendah. Nilai asal dipasang lagi saat tidak ada aturan yang cocok.
 */
class AutoProfileController(private val context: Context) {

    private val store = KernelConfigStore.get(context)
    private val reader = KernelInfoReader()
    private var hardware: Pair<List<CpuCoreInfo>, GpuInfo>? = null
    private var hot = false
    private var low = false

    suspend fun tick(executor: ShellExecutor, bootId: String, suspended: Boolean, game: KernelPreset? = null) {
        val config = store.config.value
        if (config.autoActive != null && config.autoBootId != bootId) {
            // Kernel sudah kembali ke nilai pabrik sejak reboot.
            store.update { it.copy(autoActive = null, autoBase = emptyMap(), autoBootId = "") }
            return
        }
        if (KernelTrial.active) return
        val target = when {
            suspended -> null
            config.autoEnabled -> desired(config, game)
            else -> game
        }
        if (target == config.autoActive) return
        if (target == null) release(executor) else switchTo(executor, target, bootId)
    }

    /** Pasang lagi nilai asal, mis. sebelum profil game mengambil alih. */
    suspend fun release(executor: ShellExecutor) {
        val config = store.config.value
        if (config.autoActive == null) return
        KernelEngine.write(executor, config.autoBase.map { KernelWrite(it.key, it.value) })
        store.update { it.copy(autoActive = null, autoBase = emptyMap(), autoBootId = "") }
    }

    private suspend fun switchTo(executor: ShellExecutor, target: KernelPreset, bootId: String) {
        val (cores, gpu) = hardware
            ?: (reader.readCpuCores(executor) to reader.readGpuInfo(executor)).also { if (it.first.isNotEmpty()) hardware = it }
        val writes = KernelPresets.writes(target, cores, gpu)
        if (writes.isEmpty()) return
        val known = store.config.value.autoBase
        val base = known + KernelEngine.read(executor, writes.map { it.path }.filter { it !in known })
        // Nilai asal disimpan dulu, baru kernel diubah.
        store.update { it.copy(autoActive = target, autoBase = base, autoBootId = bootId) }
        KernelEngine.write(executor, writes)
    }

    private fun desired(config: KernelConfig, game: KernelPreset?): KernelPreset? {
        val battery = readBattery(context)
        if (battery != null) {
            hot = battery.temperatureC >= (if (hot) config.autoHotLimit - 3 else config.autoHotLimit)
            low = !battery.plugged && battery.level <= (if (low) config.autoLowLimit + 2 else config.autoLowLimit)
        }
        val screenOn = context.getSystemService(PowerManager::class.java)?.isInteractive != false
        return when {
            // Batas suhu saat bermain sudah diurus GameTuner dengan batasnya sendiri.
            game == null && hot && config.autoHot != null -> config.autoHot
            low && config.autoLow != null -> config.autoLow
            game != null -> game
            !screenOn && config.autoScreenOff != null -> config.autoScreenOff
            battery?.plugged == true -> config.autoCharging
            else -> null
        }
    }
}
