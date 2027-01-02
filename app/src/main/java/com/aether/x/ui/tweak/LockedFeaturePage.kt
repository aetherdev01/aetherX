package com.aether.x.ui.tweak

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.LockedItem
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.Spacing

private class LockedFeature(@param:StringRes val label: Int, @param:StringRes val description: Int, val icon: ImageVector)

/**
 * Halaman yang isinya dibaca lewat root akan kosong tanpa root. Sebagai gantinya tampil daftar
 * fiturnya dalam keadaan terkunci; layar aslinya baru dibuat setelah root diizinkan.
 */
private val LockedFeatures = mapOf(
    TweakSubTab.KERNEL_MANAGER to listOf(
        LockedFeature(R.string.locked_preset, R.string.locked_preset_desc, RemixIcons.Speed),
        LockedFeature(R.string.locked_gov, R.string.locked_gov_desc, RemixIcons.Memory),
        LockedFeature(R.string.locked_freq, R.string.locked_freq_desc, RemixIcons.Tune),
        LockedFeature(R.string.locked_gpu, R.string.locked_gpu_desc, RemixIcons.DeveloperBoard),
    ),
    TweakSubTab.KERNEL_TOOLS to listOf(
        LockedFeature(R.string.locked_io, R.string.locked_io_desc, RemixIcons.SdStorage),
        LockedFeature(R.string.locked_zram, R.string.locked_zram_desc, RemixIcons.Layers),
        LockedFeature(R.string.locked_tcp, R.string.locked_tcp_desc, RemixIcons.NetworkCheck),
    ),
    TweakSubTab.BUILD_PROP to listOf(
        LockedFeature(R.string.locked_prop_edit, R.string.locked_prop_edit_desc, RemixIcons.Code),
        LockedFeature(R.string.locked_prop_backup, R.string.locked_prop_backup_desc, RemixIcons.Backup),
    ),
    TweakSubTab.ROOT_MONITOR to listOf(
        LockedFeature(R.string.locked_mon_cpu, R.string.locked_mon_cpu_desc, RemixIcons.MonitorHeart),
        LockedFeature(R.string.locked_mon_temp, R.string.locked_mon_temp_desc, RemixIcons.Thermostat),
    ),
    TweakSubTab.APP_MANAGER to listOf(
        LockedFeature(R.string.locked_app_freeze, R.string.locked_app_freeze_desc, RemixIcons.Block),
        LockedFeature(R.string.locked_app_stop, R.string.locked_app_stop_desc, RemixIcons.PowerSettingsNew),
        LockedFeature(R.string.locked_app_cache, R.string.locked_app_cache_desc, RemixIcons.CleaningServices),
    ),
    TweakSubTab.ROOT_MODULES to listOf(
        LockedFeature(R.string.locked_mod_list, R.string.locked_mod_list_desc, RemixIcons.Apps),
        LockedFeature(R.string.locked_mod_update, R.string.locked_mod_update_desc, RemixIcons.Download),
    ),
    TweakSubTab.CHARGE_CONTROL to listOf(
        LockedFeature(R.string.charge_limit_label, R.string.charge_limit_threshold_desc, RemixIcons.BatteryChargingFull),
        LockedFeature(R.string.charge_hot_label, R.string.charge_hot_desc, RemixIcons.Thermostat),
        LockedFeature(R.string.charge_current_label, R.string.charge_current_desc, RemixIcons.Bolt),
    ),
)

internal val TweakSubTab.isReadThroughRoot: Boolean get() = this in LockedFeatures

@Composable
internal fun LockedFeaturePage(route: TweakSubTab, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Group(title = str(route.label)) {
            LockedFeatures[route].orEmpty().forEach {
                LockedItem(str(it.label), str(it.description), icon = it.icon)
            }
        }
    }
}
