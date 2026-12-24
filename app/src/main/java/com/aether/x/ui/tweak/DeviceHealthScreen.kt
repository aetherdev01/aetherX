package com.aether.x.ui.tweak

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.aether.x.core.locale.AppLanguage
import com.aether.x.core.locale.LocaleManager
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.PageHeader
import com.aether.x.ui.components.SectionCard
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.icons.RemixIcons
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Health(
    val level: Int,
    val charging: Boolean,
    val tempC: Float,
    val volt: Float,
    val currentMa: Float?,
    val health: Int,
    val cycles: Int,
    val thermal: Int,
    val headroom: Float,
)

private fun readHealth(context: Context): Health {
    val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val battery = context.getSystemService(BatteryManager::class.java)
    val power = context.getSystemService(PowerManager::class.java)
    val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val scale = (i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
    val rawVolt = (i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0).toFloat()

    // Satuan arus beda antar pabrikan (µA sesuai dokumentasi, sebagian kirim mA),
    // tandanya juga bisa terbalik. Jadi: tebak satuan dari besarnya, arah dari status.
    val raw = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
    val currentMa = if (raw == Int.MIN_VALUE || raw == 0) {
        null
    } else {
        val magnitude = abs(raw.toFloat())
        if (magnitude >= 20_000f) magnitude / 1000f else magnitude
    }

    return Health(
        level = (i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) * 100 / scale,
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING,
        tempC = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
        volt = if (rawVolt > 100f) rawVolt / 1000f else rawVolt,
        currentMa = currentMa,
        health = i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) ?: 0,
        cycles = if (Build.VERSION.SDK_INT >= 34) i?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1 else -1,
        thermal = power.currentThermalStatus,
        headroom = power.getThermalHeadroom(0),
    )
}

/** Latensi koneksi TCP (tanpa root, tanpa ICMP). Null = semua percobaan gagal. */
private fun tcpPing(host: String): Pair<Int?, Int> {
    val times = (1..4).mapNotNull {
        runCatching {
            Socket().use { socket ->
                val address = InetSocketAddress(host, 443)
                val start = System.nanoTime()
                socket.connect(address, 2000)
                ((System.nanoTime() - start) / 1_000_000).toInt()
            }
        }.getOrNull()
    }
    return (if (times.isEmpty()) null else times.average().toInt()) to (4 - times.size)
}

/** Kesehatan perangkat: hanya API resmi Android, jalan di semua chipset tanpa root. */
@Composable
fun DeviceHealthScreen() {
    val context = LocalContext.current
    val en = remember(context) { LocaleManager.current(context) == AppLanguage.ENGLISH }
    fun t(id: String, english: String) = if (en) english else id

    var health by remember { mutableStateOf<Health?>(null) }
    var pings by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val owner = LocalLifecycleOwner.current

    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                health = runCatching { readHealth(context.applicationContext) }.getOrNull()
                delay(2000)
            }
        }
    }

    fun one(value: Float) = String.format(Locale.US, "%.1f", value)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageHeader(
            title = t("Kesehatan", "Health"),
            subtitle = t("Baterai, suhu, dan jaringan", "Battery, thermal, and network"),
        )
        val h = health
        SectionCard(t("Baterai", "Battery"), Modifier.cardEnterAnimation(0), RemixIcons.BatteryChargingFull, canCollapse = false) {
            val watt = h?.currentMa?.let { it / 1000f * h.volt }
            HealthRow(t("Level", "Level"), h?.let { "${it.level}%" })
            HealthRow("Status", h?.let { if (it.charging) t("Mengisi", "Charging") else t("Tidak mengisi", "Not charging") })
            HealthRow(t("Daya (perkiraan)", "Power (estimate)"), watt?.let { one(it) + " W" })
            HealthRow(t("Arus (perkiraan)", "Current (estimate)"), h?.currentMa?.let { "${it.toInt()} mA" })
            HealthRow(t("Tegangan", "Voltage"), h?.let { String.format(Locale.US, "%.2f V", it.volt) })
            HealthRow(t("Kondisi", "Condition"), h?.let {
                when (it.health) {
                    BatteryManager.BATTERY_HEALTH_GOOD -> t("Baik", "Good")
                    BatteryManager.BATTERY_HEALTH_OVERHEAT -> t("Terlalu panas", "Overheat")
                    BatteryManager.BATTERY_HEALTH_DEAD -> t("Rusak", "Dead")
                    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> t("Tegangan berlebih", "Over voltage")
                    BatteryManager.BATTERY_HEALTH_COLD -> t("Terlalu dingin", "Cold")
                    else -> t("Tidak diketahui", "Unknown")
                }
            })
            if (h != null && h.cycles >= 0) HealthRow(t("Siklus isi", "Charge cycles"), "${h.cycles}")
        }
        SectionCard(t("Suhu", "Thermal"), Modifier.cardEnterAnimation(1), RemixIcons.DeviceThermostat, canCollapse = false) {
            HealthRow(t("Suhu baterai", "Battery temperature"), h?.let { one(it.tempC) + " °C" })
            HealthRow(t("Status throttling", "Throttling status"), h?.let {
                when (it.thermal) {
                    PowerManager.THERMAL_STATUS_NONE -> t("Normal", "Normal")
                    PowerManager.THERMAL_STATUS_LIGHT -> t("Ringan", "Light")
                    PowerManager.THERMAL_STATUS_MODERATE -> t("Sedang", "Moderate")
                    else -> t("Berat", "Severe")
                }
            })
            // NaN = perangkat tidak mendukung; >= 1.0 berarti sudah di ambang throttling berat.
            HealthRow(
                t("Beban termal", "Thermal load"),
                h?.headroom?.takeUnless { it.isNaN() }?.let { "${(it * 100).toInt()}%" } ?: t("Tidak didukung", "Unsupported"),
            )
        }
        SectionCard(t("Tes ping", "Ping test"), Modifier.cardEnterAnimation(2), RemixIcons.NetworkCheck, canCollapse = false) {
            pings.forEach { (name, result) -> HealthRow(name, result) }
            LiquidButton(
                onClick = {
                    scope.launch {
                        testing = true
                        pings = withContext(Dispatchers.IO) {
                            listOf("Cloudflare" to "1.1.1.1", "Google DNS" to "8.8.8.8").map { (name, host) ->
                                val (ms, lost) = tcpPing(host)
                                name to (ms?.let { "$it ms · " + t("gagal ", "lost ") + "$lost/4" } ?: t("Gagal", "Failed"))
                            }
                        }
                        testing = false
                    }
                },
                enabled = !testing,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (testing) t("Menguji...", "Testing...") else t("Mulai tes", "Start test")) }
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value ?: "—", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
