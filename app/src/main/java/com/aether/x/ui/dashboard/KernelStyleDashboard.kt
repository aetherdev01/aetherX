package com.aether.x.ui.dashboard

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aether.x.R
import com.aether.x.core.apps.InstalledGameEntry
import com.aether.x.core.device.DeviceInfoSnapshot
import com.aether.x.core.device.toGbLabel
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

/** Dashboard: hero perangkat, gauge pemakaian, kontrol cepat, game terakhir, dan info perangkat. */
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
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "status") {
            Box(Modifier.cardEnterAnimation(index = 0)) { DeviceHero(rootGranted, deviceName, info) }
        }

        item(key = "usage") {
            Row(Modifier.cardEnterAnimation(index = 1), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GaugeCard(
                    Modifier.weight(1f), RemixIcons.Memory, stringResource(R.string.dashboard_memory),
                    info?.ramUsedFraction,
                    info?.let { "${it.usedRamBytes.toGbLabel()} / ${it.totalRamBytes.toGbLabel()}" } ?: "—",
                )
                GaugeCard(
                    Modifier.weight(1f), RemixIcons.SdStorage, stringResource(R.string.dashboard_storage),
                    info?.storageUsedFraction,
                    info?.let { "${it.usedStorageBytes.toGbLabel()} / ${it.totalStorageBytes.toGbLabel()}" } ?: "—",
                )
                GaugeCard(
                    Modifier.weight(1f), RemixIcons.BatteryFull, stringResource(R.string.dashboard_battery),
                    info?.batteryPercent?.takeIf { it >= 0 }?.let { it / 100f },
                    info?.batteryTempC?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "—",
                )
            }
        }

        item(key = "actions") {
            Column(Modifier.cardEnterAnimation(index = 2), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeading(stringResource(R.string.dashboard_quick_controls))
                FeatureTile(
                    stringResource(R.string.dashboard_performance),
                    stringResource(R.string.dashboard_performance_desc),
                    RemixIcons.RocketLaunch, onOpenTweaks,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_game_profile), stringResource(R.string.dashboard_game_profile_desc), RemixIcons.SportsEsportsFill, onOpenProfiles)
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_monitor), stringResource(if (rootGranted) R.string.dashboard_live_stats else R.string.dashboard_basic_stats), RemixIcons.MonitorHeart, onOpenMonitor)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionTile(Modifier.weight(1f), stringResource(R.string.dashboard_kernel_manager), stringResource(if (rootGranted) R.string.dashboard_cpu_controls else R.string.dashboard_root_required), RemixIcons.DeveloperBoard, onOpenKernelManager, enabled = rootGranted)
                    ActionTile(Modifier.weight(1f), stringResource(R.string.health_title), stringResource(R.string.health_desc), RemixIcons.BatteryChargingFull, onOpenHealth)
                }
            }
        }

        item(key = "games") {
            Column(Modifier.cardEnterAnimation(index = 3), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(recentGames, key = { it.packageName }) { game ->
                            val source = rememberPressScaleInteractionSource()
                            Column(
                                modifier = Modifier
                                    .width(116.dp)
                                    .animateItem()
                                    .pressScale(source)
                                    .aetherCardSurface(RoundedCornerShape(24.dp))
                                    .clickable(interactionSource = source, indication = LocalIndication.current) { onGameClick(game.packageName) }
                                    .padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Image(game.icon, game.label, Modifier.size(56.dp).clip(BadgeShape))
                                Text(game.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(
                                    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(RemixIcons.PlayArrow, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                    Text(stringResource(R.string.dashboard_launch), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "device_info") {
            Column(Modifier.cardEnterAnimation(index = 4), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeading(stringResource(R.string.dashboard_device_information))
                Column(Modifier.fillMaxWidth().aetherCardSurface(TileShape).padding(horizontal = 18.dp, vertical = 8.dp)) {
                    InfoLine(RemixIcons.DeveloperBoard, stringResource(R.string.dashboard_chipset), info?.socModel?.takeIf(String::isNotBlank) ?: info?.hardware?.takeIf(String::isNotBlank) ?: "—")
                    InfoLine(RemixIcons.Memory, stringResource(R.string.dashboard_cpu_cores), info?.cpuCores?.takeIf { it > 0 }?.toString() ?: "—")
                    InfoLine(RemixIcons.Layers, stringResource(R.string.dashboard_cpu_abi), info?.cpuAbi?.takeIf(String::isNotBlank) ?: "—")
                    InfoLine(RemixIcons.Security, stringResource(R.string.dashboard_kernel), info?.kernelVersion?.takeIf(String::isNotBlank) ?: "—", last = true)
                }
            }
        }
    }
}

private val TileShape = RoundedCornerShape(28.dp)
private val BadgeShape = RoundedCornerShape(16.dp)

@Composable
private fun DeviceHero(rootGranted: Boolean, deviceName: String, info: DeviceInfoSnapshot?) {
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
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(listOf(palette.accentContainer, palette.surface)))
            .drawBehind {
                // Lingkaran konsentris halus di pojok kanan sebagai aksen visual.
                val center = Offset(size.width * 0.94f, size.height * 0.16f)
                repeat(4) { ring ->
                    drawCircle(
                        color = palette.accent.copy(alpha = 0.16f - ring * 0.035f),
                        radius = (34 + ring * 30).dp.toPx(),
                        center = center,
                        style = Stroke(1.5.dp.toPx()),
                    )
                }
            }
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

@Composable
private fun HeroChip(icon: ImageVector, text: String) {
    val palette = LocalAetherPalette.current
    Row(
        Modifier.clip(CircleShape).background(palette.accent.copy(alpha = 0.14f)).padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = palette.accent, modifier = Modifier.size(15.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

@Composable
private fun GaugeCard(modifier: Modifier, icon: ImageVector, label: String, fraction: Float?, detail: String) {
    val colors = MaterialTheme.colorScheme
    val animated = animateFloatAsState(
        (fraction ?: 0f).coerceIn(0f, 1f),
        if (LocalReduceMotionEnabled.current) snap() else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessVeryLow),
        label = "gauge",
    )
    // Teks hanya berubah saat angka bulatnya berubah, bukan di tiap frame.
    val percent by remember { derivedStateOf { (animated.value * 100).roundToInt() } }
    Column(
        modifier = modifier.aetherCardSurface(TileShape).padding(horizontal = 8.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(74.dp).drawBehind {
                val stroke = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                val inset = stroke.width / 2
                val arc = Size(size.width - stroke.width, size.height - stroke.width)
                drawArc(colors.primary.copy(alpha = 0.16f), 135f, 270f, false, Offset(inset, inset), arc, style = stroke)
                val shown = animated.value
                if (shown > 0.005f) drawArc(colors.primary, 135f, 270f * shown, false, Offset(inset, inset), arc, style = stroke)
            },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (fraction == null) "—" else "$percent%",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onSurface,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null, tint = colors.primary, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(detail, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp),
    )
}

/** Kartu aksi utama selebar layar dengan warna aksen penuh. */
@Composable
private fun FeatureTile(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val source = rememberPressScaleInteractionSource()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(source)
            .clip(TileShape)
            .background(colors.primary)
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBadge(icon, shape = BadgeShape, container = colors.onPrimary.copy(alpha = 0.14f), tint = colors.onPrimary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onPrimary.copy(alpha = 0.82f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(RemixIcons.ArrowForward, null, tint = colors.onPrimary)
    }
}

@Composable
private fun ActionTile(modifier: Modifier, title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val source = rememberPressScaleInteractionSource()
    Column(
        modifier = modifier
            .pressScale(source)
            .aetherCardSurface(TileShape)
            .clickable(interactionSource = source, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconBadge(icon, shape = BadgeShape, size = 46.dp)
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InfoLine(icon: ImageVector, label: String, value: String, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.4f), textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
}
