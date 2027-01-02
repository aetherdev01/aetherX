package com.aether.x.ui.dashboard

import com.aether.x.ui.components.SectionHeading
import com.aether.x.ui.components.HeroChip
import com.aether.x.ui.components.heroSurface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aether.x.R
import com.aether.x.core.apps.InstalledGameEntry
import com.aether.x.core.device.DeviceInfoSnapshot
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.ui.components.IconBadge
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.aether.x.ui.components.GameIcon
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.InfoItem
import com.aether.x.ui.components.LinkItem
import androidx.compose.ui.semantics.Role

/** Dasbor: hero perangkat, monitor langsung 2x3, game terakhir, pintasan, dan info perangkat. */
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
    val liveMonitor = rememberLiveMonitor()
    LaunchedEffect(resetKey) { if (resetKey > 0) listState.scrollToItem(0) }
    val deviceName = listOfNotNull(
        info?.manufacturer?.takeIf(String::isNotBlank),
        info?.model?.takeIf(String::isNotBlank),
    ).joinToString(" ").ifBlank { stringResource(R.string.dashboard_android_device) }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "status") {
            Box(Modifier.cardEnterAnimation(index = 0)) { DeviceHero(rootGranted, deviceName, info, onOpenTweaks) }
        }

        item(key = "monitor") { LiveMonitorGrid(liveMonitor, firstEnterIndex = 1) }

        item(key = "games") {
            Column(Modifier.cardEnterAnimation(index = 4), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeading(stringResource(R.string.dashboard_recent_games))
                if (recentGames.isEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().aetherCardSurface(TileShape).padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        IconBadge(RemixIcons.VideogameAsset, shape = BadgeShape, size = 46.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(stringResource(R.string.dashboard_no_recent_games), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.dashboard_games_appear_here), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    // Seperti layar utama HP: ikon dan nama saja, ketuk untuk langsung main.
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(recentGames, key = { it.packageName }) { game ->
                            val source = rememberPressScaleInteractionSource()
                            Column(
                                modifier = Modifier
                                    .width(84.dp)
                                    .animateItem()
                                    .pressScale(source, 0.9f)
                                    .clip(BadgeShape)
                                    .clickable(
                                        interactionSource = source,
                                        indication = null,
                                        onClickLabel = stringResource(R.string.dashboard_launch),
                                    ) { onGameClick(game.packageName) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                GameIcon(game.icon, 64.dp)
                                Text(game.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        item(key = "actions") {
            Group(title = stringResource(R.string.dashboard_quick_controls), enterIndex = 5) {
                LinkItem(RemixIcons.SportsEsportsFill, stringResource(R.string.dashboard_game_profile), onOpenProfiles, description = stringResource(R.string.dashboard_game_profile_desc))
                LinkItem(RemixIcons.MonitorHeart, stringResource(R.string.dashboard_monitor), onOpenMonitor, description = stringResource(if (rootGranted) R.string.dashboard_live_stats else R.string.dashboard_basic_stats))
                LinkItem(RemixIcons.DeveloperBoard, stringResource(R.string.dashboard_kernel_manager), onOpenKernelManager, description = stringResource(if (rootGranted) R.string.dashboard_cpu_controls else R.string.dashboard_root_required), enabled = rootGranted)
                LinkItem(RemixIcons.BatteryChargingFull, stringResource(R.string.health_title), onOpenHealth, description = stringResource(R.string.health_desc))
            }
        }

        item(key = "device_info") {
            Group(title = stringResource(R.string.dashboard_device_information), enterIndex = 6) {
                InfoItem(stringResource(R.string.dashboard_chipset), info?.socModel?.takeIf(String::isNotBlank) ?: info?.hardware?.takeIf(String::isNotBlank) ?: "—", RemixIcons.DeveloperBoard)
                InfoItem(stringResource(R.string.dashboard_cpu_cores), info?.cpuCores?.takeIf { it > 0 }?.toString() ?: "—", RemixIcons.Memory)
                InfoItem(stringResource(R.string.dashboard_cpu_abi), info?.cpuAbi?.takeIf(String::isNotBlank) ?: "—", RemixIcons.Layers)
                InfoItem(stringResource(R.string.dashboard_kernel), info?.kernelVersion?.takeIf(String::isNotBlank) ?: "—", RemixIcons.Security)
            }
        }
    }
}

private val TileShape = RoundedCornerShape(28.dp)
private val BadgeShape = RoundedCornerShape(16.dp)

@Composable
private fun DeviceHero(rootGranted: Boolean, deviceName: String, info: DeviceInfoSnapshot?, onOpenTweaks: () -> Unit) {
    val unknown = stringResource(R.string.dashboard_root_manager_unknown)
    val manager by produceState(initialValue = "", rootGranted) {
        value = if (!rootGranted) "" else withContext(Dispatchers.IO) {
            val raw = runCatching { Shell.cmd("su -v").exec().out.firstOrNull() }.getOrNull().orEmpty()
            val name = listOf("Magisk", "KernelSU", "APatch").firstOrNull { raw.contains(it, ignoreCase = true) }
            if (name == null) unknown else "$name ${raw.substringBefore(':')}"
        }
    }
    val colors = MaterialTheme.colorScheme
    val palette = LocalAetherPalette.current
    val status = if (rootGranted) palette.accent else palette.warning
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heroSurface()
            .clickable(enabled = !rootGranted) { PrivilegeManager.requestRoot() }
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.clip(CircleShape).background(palette.bg.copy(alpha = 0.55f)).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PulsingDot(status)
            Text(
                stringResource(if (rootGranted) R.string.dashboard_root_active else R.string.dashboard_root_limited),
                style = MaterialTheme.typography.labelLarge, color = colors.onSurface,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(deviceName, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (rootGranted) manager.ifEmpty { "…" } else stringResource(R.string.dashboard_root_required),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            info?.let { HeroChip(RemixIcons.PhoneAndroid, "Android ${it.androidVersion}") }
            info?.refreshRateHz?.takeIf { it > 0f }?.let { HeroChip(RemixIcons.Speed, "${it.roundToInt()} Hz") }
        }
        val source = rememberPressScaleInteractionSource()
        Row(
            Modifier
                .fillMaxWidth()
                .pressScale(source)
                .clip(CircleShape)
                .background(palette.accent)
                .clickable(source, LocalIndication.current, role = Role.Button, onClick = onOpenTweaks)
                .heightIn(min = 52.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(RemixIcons.RocketLaunch, null, tint = palette.onAccent, modifier = Modifier.size(20.dp))
            Text(
                stringResource(R.string.dashboard_performance), Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.onAccent,
            )
            Icon(RemixIcons.ChevronRight, null, tint = palette.onAccent, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun PulsingDot(color: Color) {
    // Berdenyut beberapa kali lalu diam; animasi tanpa henti memaksa seluruh layar digambar ulang.
    val pulse = remember { Animatable(1f) }
    val reduceMotion = LocalReduceMotionEnabled.current
    LaunchedEffect(color, reduceMotion) {
        pulse.snapTo(1f)
        if (!reduceMotion) repeat(3) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(1600))
        }
    }
    Box(
        Modifier.size(10.dp).drawBehind {
            pulse.value.let { if (it < 1f) drawCircle(color.copy(alpha = (1f - it) * 0.5f), radius = size.minDimension * (0.5f + it * 0.7f)) }
            drawCircle(color, radius = size.minDimension * 0.4f)
        },
    )
}
