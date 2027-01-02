package com.aether.x.ui.tweak

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import com.aether.x.ui.components.RootLockedOverlay
import com.aether.x.ui.components.LockBadge
import com.aether.x.ui.components.LocalRootLock
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.ui.components.ItemIcon
import com.aether.x.ui.components.LocalHapticEnabled
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.components.SectionHeading
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.performIfEnabled
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.components.showAetherToast
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * v3.6 — Advanced -> Power Menu (khusus Root).
 *
 * Reboot biasa, soft reboot, restart SystemUI, reboot ke Recovery / Bootloader /
 * Download Mode (Odin), dan matikan perangkat. Petak memakai dialog konfirmasi;
 * mematikan HP memakai geseran penuh, yang sudah merupakan konfirmasinya sendiri.
 */
private enum class PowerAction(
    @StringRes val title: Int,
    @StringRes val description: Int,
    val icon: ImageVector,
    val command: String,
    @StringRes val confirmTitle: Int,
    @StringRes val confirmMessage: Int,
    val destructive: Boolean = false,
) {
    REBOOT(
        title = R.string.power_reboot_title,
        description = R.string.power_reboot_desc,
        icon = RemixIcons.RestartAlt,
        command = "sync; svc power reboot || reboot",
        confirmTitle = R.string.power_reboot_confirm_title,
        confirmMessage = R.string.power_reboot_confirm_msg,
    ),
    SOFT_REBOOT(
        title = R.string.power_soft_reboot_title,
        description = R.string.power_soft_reboot_desc,
        icon = RemixIcons.Refresh,
        command = "setprop ctl.restart zygote",
        confirmTitle = R.string.power_soft_reboot_confirm_title,
        confirmMessage = R.string.power_soft_reboot_confirm_msg,
    ),
    SYSTEMUI(
        title = R.string.power_systemui_title,
        description = R.string.power_systemui_desc,
        icon = RemixIcons.PhoneAndroid,
        command = "killall com.android.systemui || pkill -f com.android.systemui",
        confirmTitle = R.string.power_systemui_confirm_title,
        confirmMessage = R.string.power_systemui_confirm_msg,
    ),
    RECOVERY(
        title = R.string.power_recovery_title,
        description = R.string.power_recovery_desc,
        icon = RemixIcons.SettingsBackupRestore,
        command = "sync; reboot recovery",
        confirmTitle = R.string.power_recovery_confirm_title,
        confirmMessage = R.string.power_recovery_confirm_msg,
    ),
    BOOTLOADER(
        title = R.string.power_bootloader_title,
        description = R.string.power_bootloader_desc,
        icon = RemixIcons.DeveloperBoard,
        command = "sync; reboot bootloader",
        confirmTitle = R.string.power_bootloader_confirm_title,
        confirmMessage = R.string.power_bootloader_confirm_msg,
    ),
    DOWNLOAD(
        title = R.string.power_download_title,
        description = R.string.power_download_desc,
        icon = RemixIcons.Download,
        command = "sync; reboot download",
        confirmTitle = R.string.power_download_confirm_title,
        confirmMessage = R.string.power_download_confirm_msg,
    ),
    POWER_OFF(
        title = R.string.power_off_title,
        description = R.string.power_off_desc,
        icon = RemixIcons.PowerSettingsNew,
        command = "sync; reboot -p || svc power shutdown",
        confirmTitle = R.string.power_off_confirm_title,
        confirmMessage = R.string.power_off_confirm_msg,
        destructive = true,
    ),
}

@Composable
fun PowerMenuScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PowerAction?>(null) }

    fun execute(action: PowerAction) {
        scope.launch {
            val executor = PrivilegeManager.getExecutorAwaitingConnection()
            if (executor == null) {
                context.showAetherToast(str(R.string.kernel_manager_error_root_unavailable))
            } else {
                // Perintah reboot mematikan proses ini sebelum exec() sempat
                // kembali; hasilnya memang tidak ditunggu.
                com.aether.x.core.kernel.BootApplier.markStable(context)
                executor.exec(action.command)
            }
        }
    }

    pending?.let { action ->
        PopupDialog(
            onDismissRequest = { pending = null },
            icon = action.icon,
            iconTint = if (action.destructive) {
                com.aether.x.ui.theme.AccentRed
            } else {
                MaterialTheme.colorScheme.primary
            },
            title = str(action.confirmTitle),
            message = str(action.confirmMessage),
            confirmLabel = str(R.string.power_menu_ya_lanjutkan),
            confirmIsDestructive = action.destructive,
            onConfirm = {
                pending = null
                execute(action)
            },
            dismissLabel = str(R.string.membership_logout_cancel),
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RootLockedOverlay(str(PowerAction.POWER_OFF.confirmTitle), CircleShape, Modifier.cardEnterAnimation(0)) {
            SlideToPowerOff(
                modifier = Modifier,
                onConfirmed = { execute(PowerAction.POWER_OFF) },
                onAccessibilityClick = { pending = PowerAction.POWER_OFF },
            )
        }
        SectionHeading(str(R.string.power_menu_restart), Modifier.cardEnterAnimation(1))
        PowerTileRow(1, PowerAction.REBOOT, PowerAction.SOFT_REBOOT) { pending = it }
        PowerTileRow(2, PowerAction.SYSTEMUI, PowerAction.RECOVERY) { pending = it }
        PowerTileRow(3, PowerAction.BOOTLOADER, PowerAction.DOWNLOAD) { pending = it }
    }
}

private val TrackHeight = 76.dp
private val KnobSize = 64.dp
private val TrackInset = 6.dp

/** Geser penuh untuk mematikan HP, seperti di iOS. Dilepas sebelum ujung = kembali tanpa melakukan apa-apa. */
@Composable
private fun SlideToPowerOff(modifier: Modifier, onConfirmed: () -> Unit, onAccessibilityClick: () -> Unit) {
    val palette = LocalAetherPalette.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalHapticEnabled.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val knobPx = with(density) { KnobSize.toPx() }
    val insetPx = with(density) { TrackInset.toPx() }
    val offset = remember { Animatable(0f) }
    var travel by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    val label = str(R.string.power_slide_off)
    val actionLabel = str(R.string.power_off_title)

    LaunchedEffect(running) {
        // Kalau perintahnya gagal, kenop kembali supaya bisa dicoba lagi.
        if (running) {
            delay(3_000)
            offset.animateTo(0f, spring(0.8f, Spring.StiffnessMediumLow))
            running = false
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(TrackHeight)
            .onSizeChanged { travel = (it.width - knobPx - insetPx * 2).coerceAtLeast(1f) }
            .clip(CircleShape)
            .background(palette.surface)
            .drawBehind {
                // Warna merah mengikuti kenop.
                val progress = (offset.value / travel).coerceIn(0f, 1f)
                drawRoundRect(
                    palette.danger.copy(alpha = 0.16f + 0.5f * progress),
                    size = Size(offset.value + knobPx + insetPx * 2, size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            }
            .draggable(
                orientation = Orientation.Horizontal,
                enabled = !running,
                state = rememberDraggableState { delta ->
                    if (dragging) scope.launch { offset.snapTo((offset.value + delta).coerceIn(0f, travel)) }
                },
                onDragStarted = { start -> dragging = start.x <= offset.value + knobPx + insetPx * 2 },
                onDragStopped = {
                    if (dragging) {
                        dragging = false
                        if (offset.value >= travel * 0.92f) {
                            haptic.performIfEnabled(hapticEnabled, HapticFeedbackType.LongPress)
                            running = true
                            onConfirmed()
                            offset.animateTo(travel, tween(120))
                        } else {
                            offset.animateTo(0f, spring(0.72f, Spring.StiffnessMediumLow))
                        }
                    }
                },
            )
            .clearAndSetSemantics {
                contentDescription = actionLabel
                role = Role.Button
                onClick(actionLabel) { onAccessibilityClick(); true }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = KnobSize, end = 16.dp)
                .graphicsLayer { alpha = (1f - offset.value / travel * 1.8f).coerceIn(0f, 1f) },
        )
        Box(
            Modifier
                .padding(start = TrackInset)
                .graphicsLayer { translationX = offset.value }
                .size(KnobSize)
                .clip(CircleShape)
                .background(palette.danger),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                RemixIcons.PowerSettingsNew, null, tint = palette.onDanger,
                modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = offset.value / travel * 180f },
            )
        }
    }
}

@Composable
private fun PowerTileRow(enterIndex: Int, first: PowerAction, second: PowerAction, onClick: (PowerAction) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Max).cardEnterAnimation(enterIndex),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PowerTile(first, Modifier.weight(1f).fillMaxHeight(), onClick)
        PowerTile(second, Modifier.weight(1f).fillMaxHeight(), onClick)
    }
}

@Composable
private fun PowerTile(action: PowerAction, modifier: Modifier, onClick: (PowerAction) -> Unit) {
    val palette = LocalAetherPalette.current
    val source = rememberPressScaleInteractionSource()
    val lock = LocalRootLock.current
    val lockedState = str(R.string.root_lock_state)
    Column(
        modifier
            .pressScale(source)
            .aetherCardSurface(RoundedCornerShape(24.dp))
            .clickable(source, LocalIndication.current, role = Role.Button) { if (lock != null) lock() else onClick(action) }
            .semantics { if (lock != null) stateDescription = lockedState }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            if (lock != null) {
                ItemIcon(action.icon, palette.textMuted, palette.surfaceAlt)
                LockBadge()
            } else {
                ItemIcon(action.icon, palette.accent, palette.accentContainer)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(str(action.title), style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            Text(str(action.description), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
    }
}
