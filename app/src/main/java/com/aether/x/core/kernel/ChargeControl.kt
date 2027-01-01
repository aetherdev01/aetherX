package com.aether.x.core.kernel

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import com.aether.x.core.shell.ShellExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class BatterySnapshot(val level: Int, val temperatureC: Float, val plugged: Boolean, val charging: Boolean)

fun readBattery(context: Context): BatterySnapshot? {
    val intent: Intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    if (level < 0 || scale <= 0) return null
    return BatterySnapshot(
        level = level * 100 / scale,
        temperatureC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f,
        plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
        charging = intent.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_CHARGING,
    )
}

data class ChargeSupport(
    /** Node saklar yang ada di kernel ini, urut dari yang paling disarankan. */
    val switches: List<String> = emptyList(),
    val thresholdPath: String? = null,
    val currentPath: String? = null,
    val currentUa: Long = 0L,
) {
    val canPause: Boolean get() = switches.isNotEmpty()
    val canLimit: Boolean get() = canPause || thresholdPath != null
}

/**
 * Batas pengisian, jeda saat panas, dan batas arus. Dijalankan berkala oleh layanan AetherX;
 * semua node kembali ke setelan pabrik saat HP dimulai ulang.
 */
object ChargeControl {

    private class Switch(val path: String, val on: String, val off: String)

    /** Saklar yang hanya menghentikan baterai didahulukan dari yang memutus daya masuk. */
    private val SWITCHES = listOf(
        Switch("/sys/class/power_supply/battery/battery_charging_enabled", "1", "0"),
        Switch("/sys/class/power_supply/battery/charging_enabled", "1", "0"),
        Switch("/sys/class/power_supply/battery/mmi_charging_enable", "1", "0"),
        Switch("/sys/class/oplus_chg/battery/mmi_charging_enable", "1", "0"),
        Switch("/sys/class/power_supply/battery/charge_disable", "0", "1"),
        Switch("/sys/class/power_supply/battery/batt_slate_mode", "0", "1"),
        Switch("/proc/mtk_battery_cmd/current_cmd", "0 0", "0 1"),
        Switch("/sys/class/power_supply/battery/input_suspend", "0", "1"),
        Switch("/sys/class/qcom-battery/input_suspend", "0", "1"),
    )
    private val THRESHOLDS = listOf(
        "/sys/class/power_supply/battery/charge_control_end_threshold",
        "/sys/devices/platform/google,charger/charge_stop_level",
    )
    private const val CURRENT = "/sys/class/power_supply/battery/constant_charge_current_max"

    private const val TICK_MS = 15_000L
    private const val LEVEL_GAP = 5
    private const val HEAT_GAP = 3

    private val mutex = Mutex()
    private var support: ChargeSupport? = null
    private var levelHold = false
    private var heatHold = false
    private var engaged = false
    private var lastTick = 0L

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    suspend fun probe(executor: ShellExecutor): ChargeSupport {
        support?.let { return it }
        val script = SWITCHES.joinToString("\n") { "[ -e ${it.path} ] && echo 'S|${it.path}'" } + "\n" +
            THRESHOLDS.joinToString("\n") { "[ -e $it ] && echo 'T|$it'" } + "\n" +
            "[ -e $CURRENT ] && echo \"C|\$(cat $CURRENT)\"\ntrue"
        val result = executor.exec(script)
        if (!result.success) return ChargeSupport()
        val rows = result.output.map { it.trim().split('|', limit = 2) }.filter { it.size == 2 }
        val current = rows.firstOrNull { it[0] == "C" }?.get(1)?.toLongOrNull()?.takeIf { it >= 500_000L }
        return ChargeSupport(
            switches = rows.filter { it[0] == "S" }.map { it[1] },
            thresholdPath = rows.firstOrNull { it[0] == "T" }?.get(1),
            currentPath = CURRENT.takeIf { current != null },
            currentUa = current ?: 0L,
        ).also { support = it }
    }

    suspend fun tick(context: Context, executor: ShellExecutor, force: Boolean = false) = mutex.withLock {
        val store = KernelConfigStore.get(context)
        val config = store.config.value
        if (!config.chargeControlActive) {
            if (engaged) release(executor, config)
            return@withLock
        }
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastTick < TICK_MS) return@withLock
        lastTick = now

        val battery = readBattery(context) ?: return@withLock
        val nodes = probe(executor)
        levelHold = config.chargeLimitEnabled &&
            battery.level >= (if (levelHold) config.chargeLimit - LEVEL_GAP + 1 else config.chargeLimit)
        heatHold = config.chargeHotEnabled &&
            battery.temperatureC >= (if (heatHold) config.chargeHotLimit - HEAT_GAP else config.chargeHotLimit)

        val writes = mutableListOf<KernelWrite>()
        val switch = switchFor(config, nodes)
        val pause = switch != null && (levelHold || heatHold)
        if (switch != null && (pause || _paused.value || !engaged)) {
            writes += KernelWrite(switch.path, if (pause) switch.off else switch.on)
        }
        if (switch == null && nodes.thresholdPath != null) {
            writes += KernelWrite(nodes.thresholdPath, if (config.chargeLimitEnabled) "${config.chargeLimit}" else "100")
        }
        if (nodes.currentPath != null) {
            if (config.chargeCurrentMa > 0) {
                writes += KernelWrite(nodes.currentPath, "${config.chargeCurrentMa * 1000L}")
            } else if (config.chargeCurrentOriginalUa > 0) {
                writes += KernelWrite(nodes.currentPath, "${config.chargeCurrentOriginalUa}")
            }
        }
        if (writes.isNotEmpty()) KernelEngine.write(executor, writes)
        engaged = true
        _paused.value = pause
    }

    /** Kembalikan pengisian normal. Dipanggil saat fitur dimatikan atau layanan berhenti. */
    suspend fun stop(context: Context, executor: ShellExecutor) = mutex.withLock {
        release(executor, KernelConfigStore.get(context).config.value)
    }

    private suspend fun release(executor: ShellExecutor, config: KernelConfig) {
        val nodes = probe(executor)
        KernelEngine.write(
            executor,
            listOfNotNull(
                switchFor(config, nodes)?.let { KernelWrite(it.path, it.on) },
                nodes.thresholdPath?.let { KernelWrite(it, "100") },
                nodes.currentPath?.takeIf { config.chargeCurrentOriginalUa > 0 }
                    ?.let { KernelWrite(it, "${config.chargeCurrentOriginalUa}") },
            ),
        )
        levelHold = false
        heatHold = false
        engaged = false
        _paused.value = false
    }

    private fun switchFor(config: KernelConfig, nodes: ChargeSupport): Switch? {
        val path = config.chargeSwitch.takeIf { it in nodes.switches } ?: nodes.switches.firstOrNull() ?: return null
        return SWITCHES.first { it.path == path }
    }
}
