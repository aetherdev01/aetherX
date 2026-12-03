package com.aether.x.ui.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.x.core.apps.InstalledGameEntry
import com.aether.x.core.device.DeviceInfoSnapshot
import com.aether.x.core.device.toGbLabel

/**
 * KernelSU-inspired home layout for AetherX.
 * Uses one lazy vertical list and static Material surfaces; no backdrop sampling,
 * infinite transitions, or per-card entrance animations are created here.
 */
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
    LaunchedEffect(resetKey) {
        if (resetKey > 0) listState.scrollToItem(0)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "device_status") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Device overview",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = listOfNotNull(info?.manufacturer?.takeIf { it.isNotBlank() }, info?.model?.takeIf { it.isNotBlank() })
                        .joinToString(" ").ifBlank { "Android device" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                RootStatusCard(rootGranted = rootGranted)
            }
        }

        item(key = "quick_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionHeading("Quick actions")
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ActionTile(
                        modifier = Modifier.weight(1f),
                        title = "Performance",
                        subtitle = "System tweaks",
                        icon = Icons.Outlined.Tune,
                        onClick = onOpenTweaks,
                    )
                    ActionTile(
                        modifier = Modifier.weight(1f),
                        title = "Game profile",
                        subtitle = "Per-game setup",
                        icon = Icons.Outlined.SportsEsports,
                        onClick = onOpenProfiles,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ActionTile(
                        modifier = Modifier.weight(1f),
                        title = "Monitor",
                        subtitle = if (rootGranted) "Live statistics" else "Basic status",
                        icon = Icons.Outlined.MonitorHeart,
                        onClick = onOpenMonitor,
                    )
                    ActionTile(
                        modifier = Modifier.weight(1f),
                        title = "Kernel manager",
                        subtitle = if (rootGranted) "CPU controls" else "Root required",
                        icon = Icons.Outlined.DeveloperBoard,
                        enabled = rootGranted,
                        onClick = onOpenKernelManager,
                    )
                }
            }
        }

        item(key = "system_usage") {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionHeading("System usage")
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    UsageCard(
                        modifier = Modifier.weight(1f),
                        title = "Memory",
                        value = info?.let { "${(it.ramUsedFraction * 100f).toInt()}%" } ?: "—",
                        detail = info?.let { "${it.usedRamBytes.toGbLabel()} / ${it.totalRamBytes.toGbLabel()}" } ?: "Unavailable",
                        progress = info?.ramUsedFraction,
                        icon = Icons.Outlined.Memory,
                    )
                    UsageCard(
                        modifier = Modifier.weight(1f),
                        title = "Storage",
                        value = info?.let { "${(it.storageUsedFraction * 100f).toInt()}%" } ?: "—",
                        detail = info?.let { "${it.usedStorageBytes.toGbLabel()} / ${it.totalStorageBytes.toGbLabel()}" } ?: "Unavailable",
                        progress = info?.storageUsedFraction,
                        icon = Icons.Outlined.SdStorage,
                    )
                }
            }
        }

        item(key = "device_metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionHeading("Device information")
                InfoCard {
                    InfoLine(
                        icon = Icons.Outlined.PhoneAndroid,
                        label = "Android",
                        value = info?.let { "${it.androidVersion} (API ${it.sdkInt})" } ?: "—",
                    )
                    InfoLine(
                        icon = Icons.Outlined.DeveloperBoard,
                        label = "Chipset",
                        value = info?.socModel?.takeIf { it.isNotBlank() }
                            ?: info?.hardware?.takeIf { it.isNotBlank() } ?: "—",
                    )
                    InfoLine(
                        icon = Icons.Outlined.Memory,
                        label = "CPU cores",
                        value = info?.cpuCores?.takeIf { it > 0 }?.toString() ?: "—",
                    )
                    InfoLine(
                        icon = Icons.Outlined.Speed,
                        label = "Display refresh",
                        value = info?.refreshRateHz?.takeIf { it > 0f }?.let { "${it.toInt()} Hz" } ?: "—",
                    )
                    InfoLine(
                        icon = Icons.Outlined.PhoneAndroid,
                        label = "CPU ABI",
                        value = info?.cpuAbi?.takeIf { it.isNotBlank() } ?: "—",
                    )
                    InfoLine(
                        icon = Icons.Outlined.BatteryChargingFull,
                        label = "Battery temperature",
                        value = info?.batteryTempC?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "—",
                    )
                    InfoLine(
                        icon = Icons.Outlined.Security,
                        label = "Kernel",
                        value = info?.kernelVersion?.takeIf { it.isNotBlank() } ?: "—",
                        last = true,
                    )
                }
            }
        }

        item(key = "thermal_battery") {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionHeading("Power & thermal")
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    SimpleMetricCard(
                        modifier = Modifier.weight(1f),
                        title = "Battery",
                        value = info?.batteryPercent?.takeIf { it in 0..100 }?.let { "$it%" } ?: "—",
                        detail = when {
                            info == null -> "Unavailable"
                            info.isCharging -> "Charging"
                            else -> "On battery"
                        },
                        icon = Icons.Outlined.BatteryChargingFull,
                    )
                    SimpleMetricCard(
                        modifier = Modifier.weight(1f),
                        title = "Temperature",
                        value = info?.systemTempC?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "—",
                        detail = "System thermal sensor",
                        icon = Icons.Outlined.DeviceThermostat,
                    )
                }
            }
        }

        item(key = "recent_games") {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SectionHeading("Recently played")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = CardDefaults.outlinedCardBorder(),
                ) {
                    if (recentGames.isEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Outlined.SportsEsports, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("No recent games", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Games opened through AetherX will appear here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(recentGames, key = { it.packageName }) { game ->
                                Column(
                                    modifier = Modifier.width(112.dp).clip(RoundedCornerShape(14.dp))
                                        .clickable { onGameClick(game.packageName) }
                                        .padding(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Image(
                                        bitmap = game.icon,
                                        contentDescription = game.label,
                                        modifier = Modifier.size(54.dp).clip(RoundedCornerShape(13.dp)),
                                    )
                                    Text(
                                        game.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        minLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                        Text("Launch", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
private fun RootStatusCard(rootGranted: Boolean) {
    val container = if (rootGranted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (rootGranted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        border = CardDefaults.outlinedCardBorder(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Surface(shape = RoundedCornerShape(15.dp), color = content.copy(alpha = 0.10f)) {
                Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.padding(11.dp).size(25.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Root access", style = MaterialTheme.typography.labelMedium, color = content.copy(alpha = 0.75f))
                Text(
                    if (rootGranted) "Working" else "Not detected",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = content,
                )
                Text(
                    if (rootGranted) "Privileged system controls are available."
                    else "Basic monitoring is available; root-only tools remain locked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = content.copy(alpha = 0.78f),
                )
            }
            Surface(shape = CircleShape, color = content.copy(alpha = 0.12f)) {
                Text(
                    if (rootGranted) "ACTIVE" else "LIMITED",
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = content,
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun ActionTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val alpha = if (enabled) 1f else 0.55f
    Card(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = CardDefaults.outlinedCardBorder(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(78.dp).padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary.copy(alpha = alpha), modifier = Modifier.padding(9.dp).size(19.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun UsageCard(
    title: String,
    value: String,
    detail: String,
    progress: Float?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = CardDefaults.outlinedCardBorder(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(
                progress = { (progress ?: 0f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}

@Composable
private fun InfoCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = CardDefaults.outlinedCardBorder(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) { content() }
    }
}

@Composable
private fun InfoLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    last: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.9f))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1.4f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
}

@Composable
private fun SimpleMetricCard(
    title: String,
    value: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = CardDefaults.outlinedCardBorder(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
