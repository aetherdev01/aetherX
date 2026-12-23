package com.aether.x.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Warning
import com.aether.x.core.permission.PrivilegeManager
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.x.R
import com.aether.x.core.apps.InstalledGameEntry
import com.aether.x.core.device.DeviceInfoSnapshot
import com.aether.x.core.device.toGbLabel

/** AetherX glass dashboard: compact device hero, status, quick controls and live device facts. */
@Composable
fun KernelStyleDashboard(
    info: DeviceInfoSnapshot?,
    rootGranted: Boolean,
    recentGames: List<InstalledGameEntry>,
    onGameClick: (String) -> Unit,
    onOpenTweaks: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenMonitor: () -> Unit,
    onOpenKernelManager: () -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: androidx.compose.ui.unit.Dp = 96.dp,
    resetKey: Int = 0,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(resetKey) { if (resetKey > 0) listState.scrollToItem(0) }
    val deviceName = listOfNotNull(
        info?.manufacturer?.takeIf(String::isNotBlank),
        info?.model?.takeIf(String::isNotBlank),
    ).joinToString(" ").ifBlank { stringResource(R.string.dashboard_android_device) }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding + 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "hero") {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("AETHERX", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)
                Text(stringResource(R.string.dashboard_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(deviceName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(5.dp))
                RootStatusCard(rootGranted)
                HeroGlassCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HeroMetric(
                            Modifier.weight(1f), stringResource(R.string.dashboard_memory),
                            info?.let { "${(it.ramUsedFraction * 100f).toInt()}%" } ?: "—",
                            info?.let { "${it.usedRamBytes.toGbLabel()} / ${it.totalRamBytes.toGbLabel()}" } ?: "—",
                            info?.ramUsedFraction,
                        )
                        HeroMetric(
                            Modifier.weight(1f), stringResource(R.string.dashboard_storage),
                            info?.let { "${(it.storageUsedFraction * 100f).toInt()}%" } ?: "—",
                            info?.let { "${it.usedStorageBytes.toGbLabel()} / ${it.totalStorageBytes.toGbLabel()}" } ?: "—",
                            info?.storageUsedFraction,
                        )
                    }
                }
            }
        }

        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeading(stringResource(R.string.dashboard_quick_controls), stringResource(R.string.dashboard_quick_controls_subtitle))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_performance), stringResource(R.string.dashboard_performance_desc), Icons.Outlined.Tune, onOpenTweaks)
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_game_profile), stringResource(R.string.dashboard_game_profile_desc), Icons.Outlined.SportsEsports, onOpenProfiles)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_monitor), stringResource(if (rootGranted) R.string.dashboard_live_stats else R.string.dashboard_basic_stats), Icons.Outlined.MonitorHeart, onOpenMonitor)
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_kernel_manager), stringResource(if (rootGranted) R.string.dashboard_cpu_controls else R.string.dashboard_root_required), Icons.Outlined.DeveloperBoard, onOpenKernelManager, enabled = rootGranted)
                }
            }
        }

        item(key = "device_info") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeading(stringResource(R.string.dashboard_device_information), stringResource(R.string.dashboard_device_information_subtitle))
                GlassPanel {
                    InfoLine(Icons.Outlined.PhoneAndroid, stringResource(R.string.dashboard_android), info?.let { "${it.androidVersion} (API ${it.sdkInt})" } ?: "—")
                    InfoLine(Icons.Outlined.DeveloperBoard, stringResource(R.string.dashboard_chipset), info?.socModel?.takeIf(String::isNotBlank) ?: info?.hardware?.takeIf(String::isNotBlank) ?: "—")
                    InfoLine(Icons.Outlined.Memory, stringResource(R.string.dashboard_cpu_cores), info?.cpuCores?.takeIf { it > 0 }?.toString() ?: "—")
                    InfoLine(Icons.Outlined.Speed, stringResource(R.string.dashboard_refresh_rate), info?.refreshRateHz?.takeIf { it > 0f }?.let { "${it.toInt()} Hz" } ?: "—")
                    InfoLine(Icons.Outlined.PhoneAndroid, stringResource(R.string.dashboard_cpu_abi), info?.cpuAbi?.takeIf(String::isNotBlank) ?: "—")
                    InfoLine(Icons.Outlined.BatteryChargingFull, stringResource(R.string.dashboard_battery_temperature), info?.batteryTempC?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "—")
                    InfoLine(Icons.Outlined.Security, stringResource(R.string.dashboard_kernel), info?.kernelVersion?.takeIf(String::isNotBlank) ?: "—", last = true)
                }
            }
        }

        item(key = "power") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeading(stringResource(R.string.dashboard_power_thermal), stringResource(R.string.dashboard_power_thermal_subtitle))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile(Modifier.weight(1f), Icons.Outlined.BatteryChargingFull, stringResource(R.string.dashboard_battery), info?.batteryPercent?.takeIf { it >= 0 }?.let { "$it%" } ?: "—", stringResource(R.string.dashboard_battery_level))
                    MetricTile(Modifier.weight(1f), Icons.Outlined.DeviceThermostat, stringResource(R.string.dashboard_temperature), info?.batteryTempC?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "—", stringResource(R.string.dashboard_battery_sensor))
                }
            }
        }

        item(key = "games") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeading(stringResource(R.string.dashboard_recent_games), stringResource(R.string.dashboard_recent_games_subtitle))
                GlassPanel {
                    if (recentGames.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Outlined.SportsEsports, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(stringResource(R.string.dashboard_no_recent_games), fontWeight = FontWeight.SemiBold)
                                Text(stringResource(R.string.dashboard_games_appear_here), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                            items(recentGames, key = { it.packageName }) { game ->
                                Column(
                                    modifier = Modifier.width(104.dp).clip(RoundedCornerShape(16.dp)).clickable { onGameClick(game.packageName) }.padding(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Image(game.icon, game.label, Modifier.size(58.dp).clip(RoundedCornerShape(15.dp)))
                                    Text(game.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Outlined.PlayArrow, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                        Text(stringResource(R.string.dashboard_launch), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroGlassCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().homeCard(RoundedCornerShape(26.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
private fun GlassPanel(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().homeCard(RoundedCornerShape(22.dp)).padding(horizontal = 15.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp), content = content,
    )
}

@Composable
private fun RootStatusCard(rootGranted: Boolean) {
    val unknown = stringResource(R.string.dashboard_root_manager_unknown)
    val manager by produceState(initialValue = "", rootGranted) {
        value = if (!rootGranted) "" else withContext(Dispatchers.IO) {
            val raw = runCatching { Shell.cmd("su -v").exec().out.firstOrNull() }.getOrNull().orEmpty()
            val name = listOf("Magisk", "KernelSU", "APatch").firstOrNull { raw.contains(it, ignoreCase = true) }
            if (name == null) unknown else "$name · ${raw.substringBefore(':')}"
        }
    }
    val colors = MaterialTheme.colorScheme
    val container = if (rootGranted) colors.primaryContainer else colors.errorContainer
    val tint = if (rootGranted) colors.primary else colors.error
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(container, colors.surface)))
            .clickable(enabled = !rootGranted) { PrivilegeManager.requestRoot() }
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(if (rootGranted) Icons.Outlined.CheckCircle else Icons.Outlined.Warning, null, tint = tint, modifier = Modifier.size(36.dp))
        Column {
            Text(
                stringResource(if (rootGranted) R.string.dashboard_root_active else R.string.dashboard_root_limited),
                style = MaterialTheme.typography.titleMedium, color = colors.onSurface,
            )
            if (manager.isNotEmpty()) Text(manager, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeroMetric(modifier: Modifier, label: String, value: String, detail: String, progress: Float?) {
    Column(modifier = modifier.clip(RoundedCornerShape(16.dp)).homeCard(RoundedCornerShape(16.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        LinearProgressIndicator({ (progress ?: 0f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(4.dp), color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ActionTile(modifier: Modifier, title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, enabled: Boolean = true) {
    val alpha = if (enabled) 1f else 0.48f
    Row(
        modifier = modifier.height(76.dp).clip(RoundedCornerShape(19.dp)).homeCard(RoundedCornerShape(19.dp)).clickable(enabled, onClick = onClick).padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).homeCard(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = alpha), modifier = Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun InfoLine(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, last: Boolean = false) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.9f))
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1.4f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!last) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f))
    }
}

@Composable
private fun MetricTile(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String, detail: String) {
    Column(modifier.clip(RoundedCornerShape(19.dp)).homeCard(RoundedCornerShape(19.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Modifier.homeCard(shape: androidx.compose.ui.graphics.Shape): Modifier =
    clip(shape).background(MaterialTheme.colorScheme.surface)
