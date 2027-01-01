package com.aether.x.ui.tweak

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.ui.components.ChoiceItem
import com.aether.x.ui.components.EmptyState
import com.aether.x.ui.components.ExpandReveal
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LoadingRows
import com.aether.x.ui.components.RefreshButton
import com.aether.x.ui.components.SliderItem
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import java.util.Locale
import kotlin.math.roundToInt

/** Kernel Tools (khusus root). Lihat [KernelToolsViewModel]. */
@Composable
fun KernelToolsSection(
    modifier: Modifier = Modifier,
    viewModel: KernelToolsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                str(R.string.kernel_tools_i_o_jaringan_dan_memori),
                style = MaterialTheme.typography.bodySmall,
                color = LocalAetherPalette.current.textSecondary,
                modifier = Modifier.weight(1f),
            )
            RefreshButton(state.loading, str(R.string.kernel_manager_refresh_cd), viewModel::refresh)
        }

        if (state.loading) {
            LoadingRows(6)
            return@Column
        }
        if (!state.rootAvailable) {
            EmptyState(RemixIcons.Lock, str(R.string.kernel_tools_akses_root_tidak_tersedia))
            return@Column
        }

        Group(title = str(R.string.kernel_tools_io_scheduler_title), enterIndex = 0) {
            if (state.blockDevices.isEmpty()) ToolHint(str(R.string.kernel_tools_perangkat_blok_tidak_terdeteksi))
            state.blockDevices.forEach { dev ->
                val current = dev.currentScheduler
                if (current != null && dev.availableSchedulers.isNotEmpty()) {
                    ChoiceItem(
                        label = dev.name,
                        description = str(R.string.kernel_tools_scheduler_antrean_i_o),
                        options = dev.availableSchedulers,
                        selected = current,
                        optionLabel = { it },
                        onSelect = { viewModel.setScheduler(dev.name, it, activity) },
                        icon = RemixIcons.SdStorage,
                    )
                }
                dev.readAheadKb?.let { readAhead ->
                    ChoiceItem(
                        label = str(R.string.kernel_tools_read_ahead_label, dev.name),
                        options = (listOf(128, 256, 512, 1024, 2048, 4096) + readAhead).distinct().sorted(),
                        selected = readAhead,
                        optionLabel = { "$it KB" },
                        onSelect = { viewModel.setReadAhead(dev.name, it, activity) },
                        icon = RemixIcons.Download,
                    )
                }
            }
        }

        Group(title = str(R.string.kernel_tools_jaringan_tcp), enterIndex = 1) {
            val current = state.tcpCurrent
            if (current != null && state.tcpAvailable.isNotEmpty()) {
                ChoiceItem(
                    label = str(R.string.kernel_tools_tcp_congestion_control_label),
                    description = str(R.string.kernel_tools_algoritma_pengatur_kemacetan_jaringan),
                    options = state.tcpAvailable,
                    selected = current,
                    optionLabel = { it },
                    onSelect = { viewModel.setTcp(it, activity) },
                    icon = RemixIcons.NetworkCheck,
                )
            } else {
                ToolHint(str(R.string.kernel_tools_kernel_ini_tidak_menyediakan_pilihan))
            }
        }

        Group(title = str(R.string.kernel_tools_memori_virtual), enterIndex = 2) {
            state.swappiness?.let { value ->
                var slider by remember(value) { mutableFloatStateOf(value.toFloat()) }
                SliderItem(
                    label = str(R.string.kernel_tools_swappiness_label),
                    description = str(R.string.kernel_tools_seberapa_agresif_kernel_memindahkan_memo),
                    valueText = slider.roundToInt().toString(),
                    value = slider,
                    range = 0f..200f,
                    onValueChange = { slider = it },
                    onValueChangeFinished = { viewModel.setSwappiness(slider.roundToInt(), activity) },
                )
            }
            state.vfsCachePressure?.let { value ->
                var slider by remember(value) { mutableFloatStateOf(value.toFloat()) }
                SliderItem(
                    label = str(R.string.kernel_tools_vfs_cache_pressure_label),
                    description = str(R.string.kernel_tools_seberapa_cepat_cache_direktori_inode),
                    valueText = slider.roundToInt().toString(),
                    value = slider,
                    range = 1f..500f,
                    onValueChange = { slider = it },
                    onValueChangeFinished = { viewModel.setVfsCachePressure(slider.roundToInt(), activity) },
                )
            }
            if (state.swappiness == null && state.vfsCachePressure == null) {
                ToolHint(str(R.string.kernel_tools_parameter_memori_virtual_tidak_terbaca))
            }
        }

        ZramGroup(state, viewModel::setZram)
    }
}

/** Pilihan disusun dulu, lalu dipasang sekaligus: setiap perubahan mengosongkan swap sekali. */
@Composable
private fun ZramGroup(state: KernelToolsUiState, onApply: (Long, String) -> Unit) {
    Group(title = "ZRAM", enterIndex = 3) {
        if (state.zramAlgorithms.isEmpty()) {
            ToolHint(str(R.string.kernel_tools_zram_tidak_aktif_di_perangkat))
            return@Group
        }
        val current = state.zramSizeBytes ?: 0L
        val currentAlgorithm = state.zramAlgorithm?.takeIf { it in state.zramAlgorithms } ?: state.zramAlgorithms.first()
        var size by remember(current) { mutableLongStateOf(current) }
        var algorithm by remember(currentAlgorithm) { mutableStateOf(currentAlgorithm) }
        val sizes = remember(current, state.ramBytes) {
            // Paling besar setara RAM; lebih dari itu justru memperlambat.
            (listOf(1L, 2L, 3L, 4L, 6L, 8L, 12L, 16L).map { it * GIB }.filter { it <= state.ramBytes + GIB / 2 } + current)
                .distinct().sorted()
        }
        ChoiceItem(
            label = str(R.string.crosshair_size_label),
            description = str(R.string.zram_size_desc),
            options = sizes,
            selected = size,
            optionLabel = { if (it == 0L) str(R.string.zram_off) else String.format(Locale.US, "%.1f GB", it / GIB.toDouble()) },
            onSelect = { size = it },
            icon = RemixIcons.Memory,
            enabled = !state.zramBusy,
        )
        ChoiceItem(
            label = str(R.string.kernel_tools_algoritma),
            description = str(R.string.zram_algorithm_desc),
            options = state.zramAlgorithms,
            selected = algorithm,
            optionLabel = { it },
            onSelect = { algorithm = it },
            icon = RemixIcons.Layers,
            enabled = !state.zramBusy,
        )
        state.zramMessage?.let { ToolHint(it) }
        // Tombol baru muncul kalau ada yang berubah.
        val changed = size > 0L && (size != current || algorithm != currentAlgorithm)
        ExpandReveal(changed || state.zramBusy) {
            GroupItem {
                LiquidButton(
                    onClick = { onApply(size, algorithm) },
                    enabled = !state.zramBusy && changed,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.zramBusy) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(16.dp), strokeWidth = 2.dp)
                    Text(str(if (state.zramBusy) R.string.zram_working else R.string.zram_apply))
                }
            }
        }
    }
}

private const val GIB = 1_073_741_824L

@Composable
private fun ToolHint(text: String) {
    GroupItem {
        Text(text, style = MaterialTheme.typography.bodySmall, color = LocalAetherPalette.current.textSecondary)
    }
}
