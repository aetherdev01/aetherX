package com.aether.x.ui.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.ui.components.GaugeRing
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.LevelBar
import com.aether.x.ui.components.RollingText
import com.aether.x.ui.theme.LocalAetherPalette

/**
 * Beban CPU per-core dan GPU secara langsung. Hanya dipanggil saat root diizinkan.
 * Pembacaan berjalan selama layar ini tampil, lihat [RootMonitorViewModel].
 */
@Composable
fun RootMonitorSection(
    modifier: Modifier = Modifier,
    viewModel: RootMonitorViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val palette = LocalAetherPalette.current

    DisposableEffect(Unit) {
        viewModel.onResume()
        onDispose { viewModel.onPause() }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!state.nativeAvailable) {
            Group { Message(str(R.string.root_monitor_native_unavailable)) }
        } else {
            val cpu = state.cpuAggregateHistory.lastOrNull() ?: 0f
            val gpu = state.gpuLoadHistory.lastOrNull()
            Group(enterIndex = 0) {
                GroupItem {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        LoadGauge(str(R.string.root_monitor_section_cpu), if (state.hasSamples) cpu else null)
                        LoadGauge(
                            str(R.string.root_monitor_section_gpu), gpu,
                            state.gpuFreqMhz?.let { str(R.string.root_monitor_gpu_freq_format, it) },
                        )
                    }
                }
            }

            Group(title = str(R.string.root_monitor_section_cpu), enterIndex = 1) {
                if (!state.hasSamples) {
                    Message(
                        str(
                            if (state.cpuStalledAttempts >= CPU_STALLED_THRESHOLD) R.string.root_monitor_cpu_stalled
                            else R.string.root_monitor_waiting_samples,
                        ),
                    )
                } else {
                    GroupItem { RealtimeLineChart(state.cpuAggregateHistory, 100f, palette.accent) }
                    if (state.cpuPerCoreLatest.isNotEmpty()) {
                        GroupItem {
                            state.cpuPerCoreLatest.withIndex().chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                    pair.forEach { (index, percent) -> CoreLoad(index, percent, Modifier.weight(1f)) }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            Group(title = str(R.string.root_monitor_section_gpu), enterIndex = 2) {
                if (gpu == null) {
                    Message(str(R.string.root_monitor_gpu_unsupported))
                } else {
                    GroupItem { RealtimeLineChart(state.gpuLoadHistory, 100f, palette.accent) }
                }
            }
        }

        AdvancedHardwareMetricsCard(enterIndex = 3)
    }
}

/** Warna naik dari aksen ke kuning lalu merah sesuai beban. */
@Composable
private fun loadColor(percent: Float): Color {
    val palette = LocalAetherPalette.current
    return when {
        percent >= 90f -> palette.danger
        percent >= 70f -> palette.warning
        else -> palette.accent
    }
}

@Composable
private fun LoadGauge(label: String, percent: Float?, caption: String? = null) {
    val palette = LocalAetherPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GaugeRing((percent ?: 0f) / 100f, size = 116.dp, stroke = 11.dp, color = loadColor(percent ?: 0f)) {
            RollingText(
                percent?.let { "${it.toInt()}%" } ?: "—",
                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                palette.textPrimary,
            )
        }
        Text(label, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
        if (caption != null) RollingText(caption, MaterialTheme.typography.labelMedium, palette.textSecondary)
    }
}

@Composable
private fun CoreLoad(index: Int, percent: Float, modifier: Modifier) {
    val palette = LocalAetherPalette.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(
                str(R.string.root_monitor_cpu_core_format, index),
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${percent.coerceIn(0f, 100f).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textPrimary,
            )
        }
        LevelBar(percent / 100f, color = loadColor(percent))
    }
}

@Composable
private fun Message(text: String) {
    GroupItem { Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalAetherPalette.current.textSecondary) }
}
