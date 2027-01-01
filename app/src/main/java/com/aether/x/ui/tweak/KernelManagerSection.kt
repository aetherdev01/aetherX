package com.aether.x.ui.tweak

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.kernel.CpuCoreInfo
import com.aether.x.core.kernel.GpuInfo
import com.aether.x.core.kernel.KernelPreset
import com.aether.x.core.kernel.KernelPresets
import com.aether.x.core.locale.str
import com.aether.x.ui.components.ChoiceItem
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.InfoItem
import com.aether.x.ui.components.LevelBar
import com.aether.x.ui.components.LiquidPillOption
import com.aether.x.ui.components.LiquidPillTabs
import com.aether.x.ui.components.LoadingRows
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.NoteText
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.components.RefreshButton
import com.aether.x.ui.components.RollingText
import com.aether.x.ui.components.SliderItem
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun KernelManagerSection(
    modifier: Modifier = Modifier,
    viewModel: KernelManagerViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity
    val palette = LocalAetherPalette.current

    // Hasilnya sudah ditampilkan ViewModel sebagai toast; pesannya cukup dihabiskan.
    LaunchedEffect(state.message) { if (state.message != null) viewModel.consumeMessage() }

    state.pendingPresetRequiresAd?.let {
        PopupDialog(
            onDismissRequest = viewModel::dismissPendingPresetPrompt,
            icon = RemixIcons.Bolt,
            title = str(R.string.kernel_preset_quota_exhausted_title),
            message = str(R.string.kernel_preset_quota_exhausted_desc, KernelManagerViewModel.PRESET_FREE_USES_PER_DAY),
            confirmLabel = str(R.string.kernel_preset_watch_ad),
            onConfirm = { activity?.let(viewModel::watchAdForPendingPreset) },
            dismissLabel = str(R.string.kernel_preset_cancel),
        )
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                state.kernelVersion?.let { str(R.string.kernel_manager_version_format, it) }
                    ?: str(R.string.kernel_manager_version_unknown),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            RefreshButton(state.loading, str(R.string.kernel_manager_refresh_cd), viewModel::refresh)
        }

        if (state.loading) {
            LoadingRows(6)
            return@Column
        }

        PresetPill(state) { viewModel.applyPreset(it, activity) }

        CpuGroup(state, viewModel, activity)

        state.gpu?.let { gpu -> GpuGroup(gpu, state.revision, viewModel, activity) }
    }
}

@Composable
private fun PresetPill(state: KernelManagerUiState, onApply: (KernelPreset) -> Unit) {
    val palette = LocalAetherPalette.current
    val active = remember(state.cpuCores) { KernelPresets.active(state.cpuCores) }
    val busy = state.applyingPreset != null || state.pendingPresetRequiresAd != null
    // Pilihan baru ditahan sampai prosesnya selesai, lalu pill kembali mengikuti keadaan kernel.
    var requested by remember { mutableStateOf<KernelPreset?>(null) }
    LaunchedEffect(requested, busy) {
        if (requested != null && !busy) {
            delay(700)
            requested = null
        }
    }
    val shown = requested ?: state.applyingPreset ?: active

    Column(Modifier.cardEnterAnimation(0), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LiquidPillTabs(
            options = listOf(
                LiquidPillOption(str(R.string.kernel_preset_saver_short), RemixIcons.BatteryStd),
                LiquidPillOption(str(R.string.kernel_preset_balanced), RemixIcons.Speed),
                LiquidPillOption(str(R.string.kernel_preset_performance), RemixIcons.Bolt),
            ),
            selectedIndex = shown?.ordinal ?: -1,
            onSelect = { index ->
                val preset = KernelPreset.entries[index]
                // Mengetuk preset yang sudah aktif tidak menghabiskan kuota harian.
                if (!busy && requested == null && preset != active) {
                    requested = preset
                    onApply(preset)
                }
            },
            height = 60.dp,
            enabled = !busy && requested == null,
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.applyingPreset != null) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
                str(
                    when (shown) {
                        KernelPreset.BATTERY_SAVER -> R.string.kernel_preset_saver_desc
                        KernelPreset.BALANCED -> R.string.kernel_preset_balanced_desc
                        KernelPreset.PERFORMANCE -> R.string.kernel_preset_performance_desc
                        null -> R.string.kernel_preset_custom_desc
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.weight(1f),
            )
            state.remainingFreePresetUses?.let {
                RollingText(
                    str(R.string.kernel_preset_quota_remaining_format, it, KernelManagerViewModel.PRESET_FREE_USES_PER_DAY),
                    MaterialTheme.typography.labelSmall,
                    palette.textMuted,
                )
            }
        }
    }
}

@Composable
private fun CpuGroup(state: KernelManagerUiState, viewModel: KernelManagerViewModel, activity: Activity?) {
    val cores = state.cpuCores
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val reduceMotion = LocalReduceMotionEnabled.current
    Group(title = str(R.string.kernel_manager_section_cpu), enterIndex = 1) {
        if (cores.isEmpty()) {
            GroupItem { NoteText(str(R.string.kernel_manager_informasi_core_cpu_belum_dapat)) }
            return@Group
        }
        val index = selected.coerceIn(0, cores.lastIndex)
        GroupItem {
            cores.chunked(4).forEachIndexed { row, rowCores ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowCores.forEachIndexed { column, core ->
                        val position = row * 4 + column
                        CoreTile(core, position == index, Modifier.weight(1f)) { selected = position }
                    }
                    repeat(4 - rowCores.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        AnimatedContent(
            targetState = index,
            transitionSpec = {
                if (reduceMotion) fadeIn() togetherWith fadeOut() else {
                    val direction = if (targetState > initialState) 1 else -1
                    (slideInHorizontally { direction * it / 5 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -direction * it / 5 } + fadeOut())
                }
            },
            label = "coreControls",
        ) { position ->
            val core = cores.getOrNull(position) ?: return@AnimatedContent
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (core.isUnavailable) {
                    GroupItem { NoteText(str(R.string.kernel_manager_core_unavailable, core.coreIndex)) }
                } else {
                    FrequencyItems(core.availableFrequenciesKhz, core.minFreqKhz, core.maxFreqKhz, state.revision) { min, max ->
                        viewModel.applyCoreFrequency(core.coreIndex, min, max, activity)
                    }
                    if (core.availableGovernors.isNotEmpty()) {
                        ChoiceItem(
                            label = str(R.string.kernel_manager_governor_label),
                            description = str(R.string.kernel_manager_governor_desc_format, core.coreIndex),
                            options = core.availableGovernors,
                            selected = core.currentGovernor ?: core.availableGovernors.first(),
                            optionLabel = { it },
                            onSelect = { viewModel.applyCoreGovernor(core.coreIndex, it, activity) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoreTile(core: CpuCoreInfo, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalAetherPalette.current
    val container by animateColorAsState(if (selected) palette.accent else palette.surfaceAlt, label = "coreBg")
    val content by animateColorAsState(if (selected) palette.onAccent else palette.textPrimary, label = "coreText")
    val source = rememberPressScaleInteractionSource()
    val top = core.availableFrequenciesKhz.maxOrNull()
    Column(
        modifier
            .pressScale(source, 0.92f)
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .selectable(selected, source, LocalIndication.current, role = Role.Tab, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            str(R.string.kernel_manager_core_label, core.coreIndex),
            style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1,
        )
        RollingText(
            core.currentFreqKhz?.let { "${it / 1000}" } ?: "—",
            MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            content,
        )
        LevelBar(
            if (top != null && top > 0) (core.currentFreqKhz ?: 0) / top.toFloat() else 0f,
            color = if (selected) palette.onAccent else palette.accent,
        )
    }
}

@Composable
private fun GpuGroup(gpu: GpuInfo, revision: Int, viewModel: KernelManagerViewModel, activity: Activity?) {
    Group(title = str(R.string.kernel_manager_section_gpu), enterIndex = 2) {
        if (gpu.isUnavailable) {
            GroupItem {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(RemixIcons.Info, null, Modifier.size(20.dp), tint = LocalAetherPalette.current.textMuted)
                    Text(
                        str(R.string.kernel_manager_gpu_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalAetherPalette.current.textSecondary,
                    )
                }
            }
            return@Group
        }
        InfoItem(
            str(R.string.game_monitor_sekarang),
            gpu.currentFreqKhz?.let { mhz(it) } ?: "—",
            RemixIcons.DeveloperBoard,
        )
        FrequencyItems(gpu.availableFrequenciesKhz, gpu.minFreqKhz, gpu.maxFreqKhz, revision) { min, max ->
            viewModel.applyGpuFrequency(min, max, activity)
        }
        if (gpu.availableGovernors.isNotEmpty()) {
            ChoiceItem(
                label = str(R.string.kernel_manager_gpu_governor_label),
                description = str(R.string.kernel_manager_gpu_governor_desc),
                options = gpu.availableGovernors,
                selected = gpu.currentGovernor ?: gpu.availableGovernors.first(),
                optionLabel = { it },
                onSelect = { viewModel.applyGpuGovernor(it, activity) },
            )
        }
    }
}

@Composable
private fun FrequencyItems(
    frequencies: List<Int>,
    currentMin: Int?,
    currentMax: Int?,
    revision: Int,
    onChange: (min: Int?, max: Int?) -> Unit,
) {
    if (frequencies.size < 2) return
    val last = frequencies.lastIndex
    var min by remember(frequencies, currentMin, revision) {
        mutableFloatStateOf((currentMin?.let { v -> frequencies.indexOfFirst { it >= v }.takeIf { it >= 0 } } ?: 0).toFloat())
    }
    var max by remember(frequencies, currentMax, revision) {
        mutableFloatStateOf((currentMax?.let { v -> frequencies.indexOfLast { it <= v }.takeIf { it >= 0 } } ?: last).toFloat())
    }
    val steps = (last - 1).coerceAtLeast(0)
    SliderItem(
        label = str(R.string.kernel_manager_freq_min_label),
        description = "",
        valueText = mhz(frequencies[min.roundToInt()]),
        value = min,
        range = 0f..last.toFloat(),
        steps = steps,
        onValueChange = { min = it.coerceAtMost(max) },
        onValueChangeFinished = { onChange(frequencies[min.roundToInt()], null) },
    )
    SliderItem(
        label = str(R.string.kernel_manager_freq_max_label),
        description = "",
        valueText = mhz(frequencies[max.roundToInt()]),
        value = max,
        range = 0f..last.toFloat(),
        steps = steps,
        onValueChange = { max = it.coerceAtLeast(min) },
        onValueChangeFinished = { onChange(null, frequencies[max.roundToInt()]) },
    )
}

@Composable
private fun mhz(khz: Int): String = str(R.string.kernel_manager_freq_mhz_format, khz / 1000)
