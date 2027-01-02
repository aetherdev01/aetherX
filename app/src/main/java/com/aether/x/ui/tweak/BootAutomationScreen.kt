package com.aether.x.ui.tweak

import com.aether.x.ui.components.LocalRootLock
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.R
import com.aether.x.core.kernel.KernelConfigStore
import com.aether.x.core.kernel.KernelPreset
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.SectionCard
import com.aether.x.ui.components.ChoiceItem
import com.aether.x.ui.components.TweakSlider
import com.aether.x.ui.components.TweakSwitch
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.Spacing
import kotlin.math.roundToInt

/** Terapkan saat boot, uji coba 30 detik, dan profil otomatis. Dijalankan oleh layanan AetherX. */
@Composable
internal fun BootAutomationScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { KernelConfigStore.get(context) }
    val config by store.config.collectAsStateWithLifecycle()
    val palette = LocalAetherPalette.current
    // Layar ini menulis langsung ke penyimpanan, jadi tombolnya ikut dikunci di sini.
    val locked = LocalRootLock.current != null

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        AnimatedVisibility(config.safeMode) {
            SectionCard(
                title = stringResource(R.string.boot_safe_title),
                watermarkIcon = RemixIcons.Warning,
                accent = palette.warning,
                canCollapse = false,
            ) {
                Hint(stringResource(R.string.boot_safe_message))
                LiquidButton(
                    onClick = { store.update { it.copy(safeMode = false, applyOnBoot = true) } },
                    enabled = !locked,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.boot_safe_reenable)) }
            }
        }

        SectionCard(title = null, canCollapse = false) {
            val savedCount = config.saved.size + if (config.zramBytes > 0L) 1 else 0
            TweakSwitch(
                label = stringResource(R.string.boot_apply_label),
                description = stringResource(R.string.boot_apply_desc),
                checked = config.applyOnBoot,
                onCheckedChange = { on -> store.update { it.copy(applyOnBoot = on, safeMode = if (on) false else it.safeMode) } },
                icon = RemixIcons.SettingsBackupRestore,
            )
            Hint(
                if (savedCount == 0) stringResource(R.string.boot_saved_none)
                else stringResource(R.string.boot_saved_count, savedCount),
            )
            if (savedCount > 0) {
                LiquidOutlinedButton(
                    onClick = { store.update { it.copy(saved = emptyMap(), zramBytes = 0L, zramAlgorithm = "") } },
                    enabled = !locked,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.boot_saved_clear)) }
            }
            TweakSwitch(
                label = stringResource(R.string.trial_title),
                description = stringResource(R.string.trial_desc),
                checked = config.trialEnabled,
                onCheckedChange = { on -> store.update { it.copy(trialEnabled = on) } },
                icon = RemixIcons.History,
            )
        }

        SectionCard(title = null, canCollapse = false) {
            TweakSwitch(
                label = stringResource(R.string.auto_game_title),
                description = stringResource(R.string.auto_game_desc),
                checked = config.autoGame,
                onCheckedChange = { on -> store.update { it.copy(autoGame = on) } },
                icon = RemixIcons.SportsEsports,
            )
            AnimatedVisibility(config.autoGame || locked) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    LimitSlider(R.string.auto_game_heat, config.autoGameHeat, 38f..48f, "°C") { v ->
                        store.update { it.copy(autoGameHeat = v) }
                    }
                    Hint(stringResource(R.string.auto_game_note))
                }
            }
        }

        SectionCard(title = null, canCollapse = false) {
            TweakSwitch(
                label = stringResource(R.string.auto_title),
                description = stringResource(R.string.auto_desc),
                checked = config.autoEnabled,
                onCheckedChange = { on -> store.update { it.copy(autoEnabled = on) } },
                icon = RemixIcons.RocketLaunch,
            )
            config.autoActive?.let { Hint(stringResource(R.string.auto_active_now, presetLabel(it))) }
            AnimatedVisibility(config.autoEnabled || locked) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Rule(
                        R.string.auto_rule_hot, stringResource(R.string.auto_rule_hot_desc, config.autoHotLimit),
                        RemixIcons.Thermostat, config.autoHot,
                    ) { p -> store.update { it.copy(autoHot = p) } }
                    if (config.autoHot != null) {
                        LimitSlider(R.string.auto_hot_limit, config.autoHotLimit, 38f..50f, "°C") { v ->
                            store.update { it.copy(autoHotLimit = v) }
                        }
                    }
                    Rule(
                        R.string.auto_rule_low, stringResource(R.string.auto_rule_low_desc, config.autoLowLimit),
                        RemixIcons.BatteryAlert, config.autoLow,
                    ) { p -> store.update { it.copy(autoLow = p) } }
                    if (config.autoLow != null) {
                        LimitSlider(R.string.auto_low_limit, config.autoLowLimit, 5f..50f, "%") { v ->
                            store.update { it.copy(autoLowLimit = v) }
                        }
                    }
                    Rule(
                        R.string.auto_rule_screen, stringResource(R.string.auto_rule_screen_desc),
                        RemixIcons.DarkMode, config.autoScreenOff,
                    ) { p -> store.update { it.copy(autoScreenOff = p) } }
                    Rule(
                        R.string.auto_rule_charging, stringResource(R.string.auto_rule_charging_desc),
                        RemixIcons.Bolt, config.autoCharging,
                    ) { p -> store.update { it.copy(autoCharging = p) } }
                }
            }
        }
    }
}

@Composable
private fun Rule(
    @StringRes label: Int,
    description: String,
    icon: ImageVector,
    selected: KernelPreset?,
    onSelect: (KernelPreset?) -> Unit,
) {
    ChoiceItem(
        plain = true,
        label = stringResource(label),
        description = description,
        options = listOf<KernelPreset?>(null) + KernelPreset.entries,
        selected = selected,
        optionLabel = { it?.let { preset -> presetLabel(preset) } ?: stringResource(R.string.auto_none) },
        onSelect = onSelect,
        icon = icon,
    )
}

@Composable
private fun presetLabel(preset: KernelPreset): String = stringResource(
    when (preset) {
        KernelPreset.BATTERY_SAVER -> R.string.kernel_preset_battery_saver
        KernelPreset.BALANCED -> R.string.kernel_preset_balanced
        KernelPreset.PERFORMANCE -> R.string.kernel_preset_performance
    },
)

/** Slider angka bulat yang baru disimpan saat jari dilepas. */
@Composable
internal fun LimitSlider(
    @StringRes label: Int,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    description: String = "",
    onChange: (Int) -> Unit,
) {
    var slider by remember(value) { mutableFloatStateOf(value.toFloat()) }
    TweakSlider(
        label = stringResource(label),
        description = description,
        valueText = "${slider.roundToInt()}$unit",
        value = slider.coerceIn(range),
        range = range,
        steps = 0,
        onValueChange = { slider = it },
        onValueChangeFinished = { onChange(slider.roundToInt()) },
    )
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
