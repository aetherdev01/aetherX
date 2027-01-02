package com.aether.x.ui.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.aether.x.R
import com.aether.x.core.device.LiveSample
import com.aether.x.core.device.LiveStats
import com.aether.x.core.device.NetworkStat
import com.aether.x.core.device.PowerStat
import com.aether.x.core.device.SpaceStat
import com.aether.x.core.device.toGbLabel
import com.aether.x.ui.components.ItemIcon
import com.aether.x.ui.components.LevelBar
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.RollingText
import com.aether.x.ui.components.SectionHeading
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import java.util.Locale
import kotlin.math.roundToInt

private const val TREND_SIZE = 24
private const val LOW_FRACTION = 0.15f
private val CardShape = RoundedCornerShape(24.dp)

/** Riwayat singkat untuk garis kecil di kartu. [tick] naik tiap pembacaan, termasuk saat nilainya sama. */
internal data class Trend(val values: List<Float> = emptyList(), val tick: Int = 0) {
    fun push(value: Float) = Trend((values + value).takeLast(TREND_SIZE), tick + 1)
}

/** Tiap kartu hanya membaca statusnya sendiri, jadi satu angka berubah tidak menyusun ulang kartu lain. */
@Stable
internal class LiveMonitorState {
    var ready by mutableStateOf(false)
    var ram by mutableStateOf<SpaceStat?>(null)
    var storage by mutableStateOf<SpaceStat?>(null)
    var network by mutableStateOf<NetworkStat?>(null)
    var power by mutableStateOf<PowerStat?>(null)
    var networkTrend by mutableStateOf(Trend())
    var wattTrend by mutableStateOf(Trend())
    var ampereTrend by mutableStateOf(Trend())
    private var samples = 0

    fun accept(sample: LiveSample) {
        ram = sample.ram
        storage = sample.storage
        power = sample.power
        network = sample.network
        sample.network?.let { networkTrend = networkTrend.push((it.downPerSecond + it.upPerSecond).toFloat()) }
        sample.power?.watt?.let { wattTrend = wattTrend.push(it) }
        sample.power?.ampere?.let { ampereTrend = ampereTrend.push(it) }
        // Jaringan butuh dua pembacaan sebelum bisa disebut tidak tersedia.
        if (++samples >= 2) ready = true
    }
}

/** Dipegang di luar daftar supaya riwayat grafik tidak hilang saat kartunya tergulir keluar layar. */
@Composable
internal fun rememberLiveMonitor(): LiveMonitorState {
    val state = remember { LiveMonitorState() }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            LiveStats.samples(context).collect { state.accept(it) }
        }
    }
    return state
}

@Composable
internal fun LiveMonitorGrid(state: LiveMonitorState, firstEnterIndex: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(stringResource(R.string.live_heading), Modifier.cardEnterAnimation(firstEnterIndex))
        CardRow(firstEnterIndex) { card ->
            SpaceCard(card, RemixIcons.Memory, stringResource(R.string.dashboard_memory)) { state.ram }
            SpaceCard(card, RemixIcons.SdStorage, stringResource(R.string.dashboard_storage)) { state.storage }
        }
        CardRow(firstEnterIndex + 1) { card ->
            NetworkCard(card, state)
            BatteryCard(card, state)
        }
        CardRow(firstEnterIndex + 2) { card ->
            WattCard(card, state)
            AmpereCard(card, state)
        }
    }
}

@Composable
private fun CardRow(enterIndex: Int, content: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth().cardEnterAnimation(enterIndex), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        content(Modifier.weight(1f))
    }
}

@Composable
private fun SpaceCard(modifier: Modifier, icon: ImageVector, label: String, read: () -> SpaceStat?) {
    val stat = read()
    val palette = LocalAetherPalette.current
    val used = stat?.usedFraction ?: 0f
    val tint = if (stat != null && 1f - used <= LOW_FRACTION) palette.warning else palette.accent
    MonitorCard(
        modifier, icon, label, tint,
        value = stat?.freeBytes?.toGbLabel() ?: "—",
        unit = if (stat != null) stringResource(R.string.live_left) else "",
        detail = stat?.let { stringResource(R.string.live_total, it.totalBytes.toGbLabel()) }
            ?: stringResource(R.string.live_waiting),
    ) { LevelBar(used, color = tint) }
}

@Composable
private fun NetworkCard(modifier: Modifier, state: LiveMonitorState) {
    val stat = state.network
    val (value, unit) = stat?.let { speedLabel(it.downPerSecond) } ?: ("—" to "")
    MonitorCard(
        modifier, RemixIcons.NetworkCheck, stringResource(R.string.live_network), LocalAetherPalette.current.accent,
        value = value, unit = unit,
        detail = when {
            stat != null -> stringResource(R.string.live_upload, speedLabel(stat.upPerSecond).let { "${it.first} ${it.second}" })
            state.ready -> stringResource(R.string.live_unavailable)
            else -> stringResource(R.string.live_waiting)
        },
        // Lalu lintas latar beberapa KB tidak digambar seperti lonjakan besar.
    ) { Sparkline(state.networkTrend, floor = 64f * 1024) }
}

@Composable
private fun BatteryCard(modifier: Modifier, state: LiveMonitorState) {
    val power = state.power
    val palette = LocalAetherPalette.current
    val percent = power?.percent
    val tint = if (percent != null && !power.charging && percent / 100f <= LOW_FRACTION) palette.warning else palette.accent
    MonitorCard(
        modifier,
        if (power?.charging == true) RemixIcons.BatteryChargingFull else RemixIcons.BatteryFull,
        stringResource(R.string.dashboard_battery), tint,
        value = percent?.toString() ?: "—",
        unit = if (percent != null) "%" else "",
        detail = batteryDetail(power),
    ) { LevelBar((percent ?: 0) / 100f, color = tint) }
}

@Composable
private fun batteryDetail(power: PowerStat?): String {
    if (power == null) return stringResource(R.string.live_waiting)
    if (power.full) return stringResource(R.string.live_battery_full)
    val minutes = power.remainingMinutes
        ?: return stringResource(if (power.charging) R.string.live_battery_charging else R.string.live_battery_using)
    val duration = if (minutes >= 60) stringResource(R.string.live_hours_minutes, minutes / 60, minutes % 60)
    else stringResource(R.string.live_minutes, minutes)
    return stringResource(if (power.charging) R.string.live_time_to_full else R.string.live_time_left, duration)
}

@Composable
private fun WattCard(modifier: Modifier, state: LiveMonitorState) {
    val power = state.power
    MonitorCard(
        modifier, RemixIcons.Bolt, stringResource(R.string.live_watt), LocalAetherPalette.current.accent,
        value = power?.watt?.let { decimal(it, 1) } ?: "—",
        unit = if (power?.watt != null) "W" else "",
        detail = stringResource(
            when {
                power?.watt == null -> if (state.ready) R.string.live_unavailable else R.string.live_waiting
                power.charging -> R.string.live_power_in
                else -> R.string.live_power_out
            },
        ),
    ) { Sparkline(state.wattTrend, floor = 2f) }
}

@Composable
private fun AmpereCard(modifier: Modifier, state: LiveMonitorState) {
    val power = state.power
    val volt = power?.volt
    MonitorCard(
        modifier, RemixIcons.Speed, stringResource(R.string.live_ampere), LocalAetherPalette.current.accent,
        value = power?.ampere?.let { decimal(it, 2) } ?: "—",
        unit = if (power?.ampere != null) "A" else "",
        detail = when {
            volt != null -> stringResource(R.string.live_voltage, decimal(volt, 2))
            state.ready -> stringResource(R.string.live_unavailable)
            else -> stringResource(R.string.live_waiting)
        },
    ) { Sparkline(state.ampereTrend, floor = 0.5f) }
}

@Composable
private fun MonitorCard(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    tint: Color,
    value: String,
    unit: String,
    detail: String,
    graph: @Composable () -> Unit,
) {
    val palette = LocalAetherPalette.current
    val type = MaterialTheme.typography
    Column(modifier.aetherCardSurface(CardShape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ItemIcon(icon, tint, tint.copy(alpha = 0.16f))
            Text(label, style = type.labelLarge, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                RollingText(value, type.titleLarge.copy(fontWeight = FontWeight.Bold), palette.textPrimary)
                Text(unit, Modifier.padding(bottom = 4.dp), style = type.labelMedium, color = palette.textSecondary, maxLines = 1)
            }
            Text(detail, style = type.labelSmall, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) { graph() }
    }
}

/** Garis riwayat yang bergeser ke kiri tiap ada titik baru. Semua gerak dibaca di fase draw. */
@Composable
private fun Sparkline(trend: Trend, floor: Float) {
    val color = LocalAetherPalette.current.accent
    val reduceMotion = LocalReduceMotionEnabled.current
    val slide = remember { Animatable(1f) }
    val peak = remember { Animatable(floor) }
    val target = maxOf(floor, trend.values.maxOrNull() ?: 0f) * 1.1f
    LaunchedEffect(trend.tick) {
        if (reduceMotion || trend.tick == 0) slide.snapTo(1f) else {
            slide.snapTo(0f)
            slide.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(target) { if (reduceMotion) peak.snapTo(target) else peak.animateTo(target, tween(450)) }
    val line = remember { Path() }
    val fill = remember { Path() }
    Box(
        Modifier.fillMaxWidth().height(26.dp).clipToBounds().drawBehind {
            val values = trend.values
            val width = 2.dp.toPx()
            if (values.size < 2) {
                drawLine(color.copy(alpha = 0.25f), center.copy(x = 0f, y = size.height - width), center.copy(x = size.width, y = size.height - width), width, StrokeCap.Round)
                return@drawBehind
            }
            val step = size.width / (TREND_SIZE - 2)
            val shift = (1f - slide.value) * step
            val usable = size.height - width * 2
            fun x(index: Int) = size.width - (values.lastIndex - index) * step + shift
            fun y(index: Int) = width + usable * (1f - (values[index] / peak.value).coerceIn(0f, 1f))
            line.rewind()
            line.moveTo(x(0), y(0))
            for (i in 1..values.lastIndex) {
                val middle = (x(i - 1) + x(i)) / 2
                line.cubicTo(middle, y(i - 1), middle, y(i), x(i), y(i))
            }
            fill.rewind()
            fill.addPath(line)
            fill.lineTo(x(values.lastIndex), size.height)
            fill.lineTo(x(0), size.height)
            fill.close()
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent)))
            drawPath(line, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        },
    )
}

private fun decimal(value: Float, digits: Int) = String.format(Locale.US, "%.${digits}f", value)

private fun speedLabel(bytesPerSecond: Long): Pair<String, String> {
    val kb = bytesPerSecond / 1024f
    return if (kb < 1000f) kb.roundToInt().toString() to "KB/s" else decimal(kb / 1024f, 1) to "MB/s"
}
