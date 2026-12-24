package com.aether.x.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import com.aether.x.ui.components.IconBadge
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.icons.RemixIcons
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
    onOpenHealth: () -> Unit,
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
        item(key = "status") { Box(Modifier.cardEnterAnimation(index = 0)) { RootStatusCard(rootGranted, deviceName) } }

        item(key = "usage") { Box(Modifier.cardEnterAnimation(index = 1)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
        } }

        item(key = "actions") { Box(Modifier.cardEnterAnimation(index = 2)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeading(stringResource(R.string.dashboard_quick_controls))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_performance), stringResource(R.string.dashboard_performance_desc), RemixIcons.Tune, onOpenTweaks)
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_game_profile), stringResource(R.string.dashboard_game_profile_desc), RemixIcons.SportsEsports, onOpenProfiles)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_monitor), stringResource(if (rootGranted) R.string.dashboard_live_stats else R.string.dashboard_basic_stats), RemixIcons.MonitorHeart, onOpenMonitor)
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_kernel_manager), stringResource(if (rootGranted) R.string.dashboard_cpu_controls else R.string.dashboard_root_required), RemixIcons.DeveloperBoard, onOpenKernelManager, enabled = rootGranted)
                }
                ActionTile(Modifier.fillMaxWidth(), stringResource(R.string.health_title), stringResource(R.string.health_desc), RemixIcons.BatteryChargingFull, onOpenHealth)
            }
        } }

        item(key = "device_info") { Box(Modifier.cardEnterAnimation(index = 3)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeading(stringResource(R.string.dashboard_device_information))
                GlassPanel {
                    InfoLine(RemixIcons.PhoneAndroid, stringResource(R.string.dashboard_android), info?.let { "${it.androidVersion} (API ${it.sdkInt})" } ?: "—")
                    InfoLine(RemixIcons.DeveloperBoard, stringResource(R.string.dashboard_chipset), info?.socModel?.takeIf(String::isNotBlank) ?: info?.hardware?.takeIf(String::isNotBlank) ?: "—")
                    InfoLine(RemixIcons.Memory, stringResource(R.string.dashboard_cpu_cores), info?.cpuCores?.takeIf { it > 0 }?.toString() ?: "—")
                    InfoLine(RemixIcons.Speed, stringResource(R.string.dashboard_refresh_rate), info?.refreshRateHz?.takeIf { it > 0f }?.let { "${it.toInt()} Hz" } ?: "—")
                    InfoLine(RemixIcons.PhoneAndroid, stringResource(R.string.dashboard_cpu_abi), info?.cpuAbi?.takeIf(String::isNotBlank) ?: "—")
                    InfoLine(RemixIcons.BatteryChargingFull, stringResource(R.string.dashboard_battery), info?.batteryPercent?.takeIf { it >= 0 }?.let { "$it%" } ?: "—")
                    InfoLine(RemixIcons.DeviceThermostat, stringResource(R.string.dashboard_battery_temperature), info?.batteryTempC?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "—")
                    InfoLine(RemixIcons.Security, stringResource(R.string.dashboard_kernel), info?.kernelVersion?.takeIf(String::isNotBlank) ?: "—", last = true)
                }
            }
        } }

        item(key = "games") { Box(Modifier.cardEnterAnimation(index = 4)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeading(stringResource(R.string.dashboard_recent_games))
                GlassPanel {
                    if (recentGames.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(RemixIcons.SportsEsports, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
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
                                        Icon(RemixIcons.PlayArrow, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                        Text(stringResource(R.string.dashboard_launch), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } }
    }
}

@Composable
private fun GlassPanel(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().homeCard(RoundedCornerShape(28.dp)).padding(horizontal = 15.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp), content = content,
    )
}

@Composable
private fun RootStatusCard(rootGranted: Boolean, deviceName: String) {
    val unknown = stringResource(R.string.dashboard_root_manager_unknown)
    val manager by produceState(initialValue = "", rootGranted) {
        value = if (!rootGranted) "" else withContext(Dispatchers.IO) {
            val raw = runCatching { Shell.cmd("su -v").exec().out.firstOrNull() }.getOrNull().orEmpty()
            val name = listOf("Magisk", "KernelSU", "APatch").firstOrNull { raw.contains(it, ignoreCase = true) }
            if (name == null) unknown else "$name · ${raw.substringBefore(':')}"
        }
    }
    val colors = MaterialTheme.colorScheme
    val container = if (rootGranted) colors.primary else colors.error
    val tint = if (rootGranted) colors.onPrimary else colors.onError
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(container)
            .clickable(enabled = !rootGranted) { PrivilegeManager.requestRoot() }
            .padding(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(if (rootGranted) RemixIcons.CheckCircle else RemixIcons.Warning, null, tint = tint, modifier = Modifier.size(36.dp))
        Column {
            Text(
                stringResource(if (rootGranted) R.string.dashboard_root_active else R.string.dashboard_root_limited),
                style = MaterialTheme.typography.titleMedium, color = tint,
            )
            Text(
                when {
                    !rootGranted -> stringResource(R.string.dashboard_root_required)
                    manager.isNotEmpty() -> manager
                    else -> deviceName
                },
                style = MaterialTheme.typography.bodySmall, color = tint.copy(alpha = 0.85f),
            )
            if (!rootGranted || manager.isNotEmpty()) Text(deviceName, style = MaterialTheme.typography.labelSmall, color = tint.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun HeroMetric(modifier: Modifier, label: String, value: String, detail: String, progress: Float?) {
    val colors = MaterialTheme.colorScheme
    val animated by animateFloatAsState((progress ?: 0f).coerceIn(0f, 1f), tween(700), label = "metric")
    Column(modifier = modifier.homeCard(RoundedCornerShape(32.dp)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(value, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = colors.primary)
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, letterSpacing = 1.8.sp, color = colors.onSurfaceVariant)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        LinearProgressIndicator({ animated }, Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), trackColor = colors.primaryContainer)
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun ActionTile(modifier: Modifier, title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, enabled: Boolean = true) {
    val alpha = if (enabled) 1f else 0.45f
    val colors = MaterialTheme.colorScheme
    val source = rememberPressScaleInteractionSource()
    Column(
        modifier = modifier
            .pressScale(source)
            .homeCard(RoundedCornerShape(32.dp))
            .clickable(interactionSource = source, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconBadge(icon, shape = RoundedCornerShape(18.dp), tint = colors.primary.copy(alpha = alpha))
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface.copy(alpha = alpha), minLines = 2, maxLines = 2)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant.copy(alpha = alpha), minLines = 2, maxLines = 2)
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
private fun Modifier.homeCard(shape: androidx.compose.ui.graphics.Shape): Modifier =
    aetherCardSurface(shape)
