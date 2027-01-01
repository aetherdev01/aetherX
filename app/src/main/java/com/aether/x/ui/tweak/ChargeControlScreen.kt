package com.aether.x.ui.tweak

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.AetherXApp
import com.aether.x.R
import com.aether.x.core.kernel.BatterySnapshot
import com.aether.x.core.kernel.ChargeControl
import com.aether.x.core.kernel.ChargeSupport
import com.aether.x.core.kernel.KernelConfig
import com.aether.x.core.kernel.KernelConfigStore
import com.aether.x.core.kernel.readBattery
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.ui.components.SectionCard
import com.aether.x.ui.components.StatusPill
import com.aether.x.ui.components.ChoiceItem
import com.aether.x.ui.components.TweakSwitch
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.Spacing
import kotlinx.coroutines.delay

/** Hanya menampilkan kontrol yang node-nya benar-benar ada di kernel perangkat. */
@Composable
internal fun ChargeControlScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { KernelConfigStore.get(context) }
    val config by store.config.collectAsStateWithLifecycle()
    val paused by ChargeControl.paused.collectAsStateWithLifecycle()
    val support by produceState<ChargeSupport?>(null) {
        value = PrivilegeManager.getExecutorAwaitingConnection()?.let { ChargeControl.probe(it) } ?: ChargeSupport()
    }
    val battery by produceState<BatterySnapshot?>(null) {
        while (true) {
            value = readBattery(context)
            delay(5_000L)
        }
    }

    fun change(transform: (KernelConfig) -> KernelConfig) {
        store.update(transform)
        AetherXApp.launchInAppScope {
            PrivilegeManager.getExecutorAwaitingConnection()
                ?.let { ChargeControl.tick(context.applicationContext, it, force = true) }
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        SectionCard(title = null, canCollapse = false) {
            battery?.let {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.charge_status, it.level, it.temperatureC),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(stringResource(if (paused) R.string.charge_paused else R.string.charge_normal))
                }
            }
            val nodes = support
            when {
                nodes == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                !nodes.canLimit && nodes.currentPath == null -> Hint(stringResource(R.string.charge_unsupported))
                else -> Hint(stringResource(R.string.charge_note))
            }
        }

        val nodes = support ?: return@Column
        if (nodes.canLimit) {
            SectionCard(title = null, canCollapse = false) {
                TweakSwitch(
                    label = stringResource(R.string.charge_limit_label),
                    description = stringResource(
                        if (nodes.canPause) R.string.charge_limit_desc else R.string.charge_limit_threshold_desc,
                    ),
                    checked = config.chargeLimitEnabled,
                    onCheckedChange = { on -> change { it.copy(chargeLimitEnabled = on) } },
                    icon = RemixIcons.BatteryChargingFull,
                )
                if (config.chargeLimitEnabled) {
                    LimitSlider(R.string.charge_limit_label, config.chargeLimit, 50f..95f, "%") { v ->
                        change { it.copy(chargeLimit = v) }
                    }
                }
                if (nodes.canPause) {
                    TweakSwitch(
                        label = stringResource(R.string.charge_hot_label),
                        description = stringResource(R.string.charge_hot_desc),
                        checked = config.chargeHotEnabled,
                        onCheckedChange = { on -> change { it.copy(chargeHotEnabled = on) } },
                        icon = RemixIcons.Thermostat,
                    )
                    if (config.chargeHotEnabled) {
                        LimitSlider(R.string.auto_hot_limit, config.chargeHotLimit, 36f..48f, "°C") { v ->
                            change { it.copy(chargeHotLimit = v) }
                        }
                    }
                }
            }
        }

        if (nodes.currentPath != null) {
            val originalUa = config.chargeCurrentOriginalUa.takeIf { it > 0 } ?: nodes.currentUa
            val options = remember(originalUa) {
                listOf(0) + listOf(500, 1000, 1500, 2000, 3000, 4000, 5000, 6000).filter { it * 1000L < originalUa }
            }
            SectionCard(title = null, canCollapse = false) {
                ChoiceItem(
                    plain = true,
                    label = stringResource(R.string.charge_current_label),
                    description = stringResource(R.string.charge_current_desc),
                    options = options,
                    selected = config.chargeCurrentMa,
                    optionLabel = { if (it == 0) stringResource(R.string.charge_current_max) else "$it mA" },
                    onSelect = { ma ->
                        change { it.copy(chargeCurrentMa = ma, chargeCurrentOriginalUa = originalUa) }
                    },
                    icon = RemixIcons.Bolt,
                )
            }
        }

        if (nodes.switches.size > 1) {
            SectionCard(title = null, canCollapse = false) {
                ChoiceItem(
                    plain = true,
                    label = stringResource(R.string.charge_method_label),
                    description = stringResource(R.string.charge_method_desc),
                    options = nodes.switches,
                    selected = config.chargeSwitch.takeIf { it in nodes.switches } ?: nodes.switches.first(),
                    optionLabel = { it.substringAfterLast('/') },
                    onSelect = { path ->
                        AetherXApp.launchInAppScope {
                            // Lepas saklar lama dulu supaya baterai tidak tertahan di dua metode.
                            PrivilegeManager.getExecutorAwaitingConnection()?.let {
                                ChargeControl.stop(context.applicationContext, it)
                                store.update { c -> c.copy(chargeSwitch = path) }
                                ChargeControl.tick(context.applicationContext, it, force = true)
                            }
                        }
                    },
                    icon = RemixIcons.Settings,
                )
            }
        }
    }
}
