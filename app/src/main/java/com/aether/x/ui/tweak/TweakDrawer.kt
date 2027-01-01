package com.aether.x.ui.tweak

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aether.x.BuildConfig
import com.aether.x.R
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.theme.Spacing

/**
 * Halaman di dalam tab Tweak. [needsRoot] = hanya bisa dibuka dengan root,
 * [ownsScroll] = halaman mengatur scroll-nya sendiri.
 */
internal enum class TweakSubTab(
    @StringRes val label: Int,
    val needsRoot: Boolean = false,
    val ownsScroll: Boolean = false,
) {
    DASHBOARD(R.string.nav_dashboard, ownsScroll = true),
    TWEAK(R.string.nav_tweak),
    GAME_LIBRARY(R.string.nav_game_library, ownsScroll = true),
    GAME_PROFILE(R.string.nav_game_profile, ownsScroll = true),
    GAME_MONITOR(R.string.tweak_monitor_game, ownsScroll = true),
    V310_CENTER(R.string.tweak_pusat_kontrol),
    DEVICE_HEALTH(R.string.health_title),
    APP_MANAGER(R.string.nav_app_manager, needsRoot = true, ownsScroll = true),
    KERNEL_MANAGER(R.string.kernel_manager_title, needsRoot = true),
    BUILD_PROP(R.string.nav_build_prop, needsRoot = true, ownsScroll = true),
    ROOT_MONITOR(R.string.nav_root_monitor, needsRoot = true),
    KERNEL_TOOLS(R.string.nav_kernel_tools, needsRoot = true),
    TERMINAL(R.string.nav_terminal, needsRoot = true, ownsScroll = true),
    BOOT_AUTOMATION(R.string.nav_boot_automation, needsRoot = true),
    CHARGE_CONTROL(R.string.nav_charge_control, needsRoot = true),
    ROOT_MODULES(R.string.nav_root_modules, needsRoot = true),
    POWER(R.string.nav_power_menu, needsRoot = true),
}

private val TweakSubTab.icon: ImageVector
    get() = when (this) {
        TweakSubTab.DASHBOARD -> RemixIcons.SpaceDashboard
        TweakSubTab.TWEAK -> RemixIcons.Tune
        TweakSubTab.GAME_LIBRARY -> RemixIcons.VideogameAsset
        TweakSubTab.GAME_PROFILE -> RemixIcons.SportsEsports
        TweakSubTab.GAME_MONITOR -> RemixIcons.Speed
        TweakSubTab.V310_CENTER -> RemixIcons.RocketLaunch
        TweakSubTab.DEVICE_HEALTH -> RemixIcons.BatteryChargingFull
        TweakSubTab.APP_MANAGER -> RemixIcons.Apps
        TweakSubTab.KERNEL_MANAGER -> RemixIcons.DeveloperBoard
        TweakSubTab.BUILD_PROP -> RemixIcons.Code
        TweakSubTab.ROOT_MONITOR -> RemixIcons.MonitorHeart
        TweakSubTab.KERNEL_TOOLS -> RemixIcons.Build
        TweakSubTab.TERMINAL -> RemixIcons.Terminal
        TweakSubTab.BOOT_AUTOMATION -> RemixIcons.SettingsBackupRestore
        TweakSubTab.CHARGE_CONTROL -> RemixIcons.Bolt
        TweakSubTab.ROOT_MODULES -> RemixIcons.Layers
        TweakSubTab.POWER -> RemixIcons.PowerSettingsNew
    }

private val MainItems = listOf(TweakSubTab.DASHBOARD, TweakSubTab.TWEAK)
private val GameItems = listOf(TweakSubTab.GAME_LIBRARY, TweakSubTab.GAME_PROFILE, TweakSubTab.GAME_MONITOR)
private val ToolItems = listOf(TweakSubTab.V310_CENTER, TweakSubTab.DEVICE_HEALTH)
private val RootItems = listOf(
    TweakSubTab.KERNEL_MANAGER, TweakSubTab.KERNEL_TOOLS, TweakSubTab.BOOT_AUTOMATION,
    TweakSubTab.CHARGE_CONTROL, TweakSubTab.ROOT_MODULES, TweakSubTab.APP_MANAGER,
    TweakSubTab.BUILD_PROP, TweakSubTab.ROOT_MONITOR, TweakSubTab.TERMINAL,
)

@Composable
internal fun TweakDrawerContent(
    selected: TweakSubTab,
    rootGranted: Boolean,
    onlineUserCount: Int,
    isOpen: Boolean,
    onSelect: (TweakSubTab) -> Unit,
) {
    val groups = listOf(
        R.string.drawer_section_main to MainItems,
        R.string.drawer_section_gaming to GameItems,
        R.string.drawer_section_tools to ToolItems,
        R.string.drawer_section_root to if (rootGranted) RootItems else emptyList(),
    )
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DrawerHeader(rootGranted, onlineUserCount)
        var order = 0
        groups.forEach { (title, items) ->
            if (items.isNotEmpty()) {
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 14.dp, top = 16.dp, bottom = 4.dp),
                )
                items.forEach { tab ->
                    DrawerItem(tab, selected == tab, isOpen, order++) { onSelect(tab) }
                }
            }
        }
        Spacer(Modifier.height(Spacing.lg))
    }
}

@Composable
private fun DrawerHeader(rootGranted: Boolean, onlineUserCount: Int) {
    val palette = LocalAetherPalette.current
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(palette.accentContainer, palette.surfaceRaised)))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(50.dp).clip(RoundedCornerShape(17.dp)).background(palette.bg.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(R.drawable.ic_aetherx_logo), null, Modifier.size(32.dp),
                    colorFilter = ColorFilter.tint(palette.accent),
                )
            }
            Column {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = colors.onSurface)
                Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DrawerChip(
                if (rootGranted) RemixIcons.CheckCircle else RemixIcons.Lock,
                stringResource(if (rootGranted) R.string.tweak_root_aktif else R.string.tweak_tanpa_root),
            )
            DrawerChip(
                RemixIcons.People,
                if (onlineUserCount >= 0) stringResource(R.string.tweak_sedang_online, onlineUserCount)
                else stringResource(R.string.tweak_menghubungkan),
                Modifier.weight(1f, fill = false),
            )
        }
    }
}

@Composable
private fun DrawerChip(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    Row(
        modifier.clip(CircleShape).background(palette.bg.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = palette.accent, modifier = Modifier.size(15.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Baris menu: masuk berurutan saat drawer dibuka, latar dan penanda beranimasi saat dipilih. */
@Composable
private fun DrawerItem(tab: TweakSubTab, selected: Boolean, drawerOpen: Boolean, order: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val source = rememberPressScaleInteractionSource()
    val container by animateColorAsState(if (selected) colors.primary.copy(alpha = 0.16f) else colors.primary.copy(alpha = 0f), label = "drawerItemBg")
    val tint by animateColorAsState(if (selected) colors.primary else colors.onSurfaceVariant, label = "drawerItemTint")
    val marker by animateDpAsState(if (selected) 20.dp else 0.dp, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "drawerMarker")
    val reveal by animateFloatAsState(
        if (drawerOpen || LocalReduceMotionEnabled.current) 1f else 0f,
        // Baris bawah memakai pegas lebih lambat sehingga menu tampak mengalir turun.
        spring(dampingRatio = 0.85f, stiffness = (900f - order * 55f).coerceAtLeast(180f)),
        label = "drawerReveal",
    )
    Row(
        modifier = Modifier
            .graphicsLayer {
                alpha = reveal
                translationX = (1f - reveal) * -28.dp.toPx()
            }
            .pressScale(source, 0.97f)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .selectable(selected, interactionSource = source, indication = LocalIndication.current, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(tab.icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            stringResource(tab.label),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.width(4.dp).height(marker).clip(CircleShape).background(colors.primary))
    }
}
