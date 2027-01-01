package com.aether.x.ui.tweak

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.aether.x.ui.components.AetherToggle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.R
import com.aether.x.core.kernel.FlashPhase
import com.aether.x.core.kernel.ModuleFlasher
import com.aether.x.core.kernel.ModuleUpdate
import com.aether.x.core.kernel.ModuleUpdateCheck
import com.aether.x.core.kernel.ModuleUpdates
import com.aether.x.core.kernel.RootModule
import com.aether.x.core.kernel.RootModuleList
import com.aether.x.core.kernel.RootModules
import com.aether.x.core.locale.str
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.core.shell.ShellExecutor
import com.aether.x.ui.components.EmptyState
import com.aether.x.ui.components.ExpandReveal
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.LoadingRows
import com.aether.x.ui.components.NoteText
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.components.RefreshButton
import com.aether.x.ui.components.RollingText
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.launch

/** Sebagian pengelola berkas melaporkan .zip sebagai berkas biner umum. */
private val ZIP_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

/** Daftar modul Magisk, KernelSU, dan APatch. Semua perubahan baru berlaku setelah restart. */
@Composable
internal fun RootModulesScreen(onOpenPower: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val palette = LocalAetherPalette.current
    var list by remember { mutableStateOf<RootModuleList?>(null) }
    var check by remember { mutableStateOf<ModuleUpdateCheck?>(null) }
    var checkRequest by remember { mutableIntStateOf(0) }
    var changed by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<RootModule?>(null) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }

    fun edit(action: suspend (ShellExecutor) -> Boolean) {
        scope.launch {
            val executor = PrivilegeManager.getExecutorAwaitingConnection()
            val ok = executor != null && action(executor)
            failed = !ok
            if (ok) changed = true
            if (executor != null) list = RootModules.list(executor)
        }
    }

    val flash by ModuleFlasher.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) ModuleFlasher.open(context, uri)
    }
    flash?.let { ModuleFlashDialog(it, onOpenPower) }

    val flashed = flash?.phase == FlashPhase.SUCCESS
    LaunchedEffect(flashed) {
        if (flashed) changed = true
        list = PrivilegeManager.getExecutorAwaitingConnection()?.let { RootModules.list(it) }
            ?: RootModuleList(null, emptyList())
    }
    val loaded = list != null
    LaunchedEffect(loaded, checkRequest) {
        val modules = list?.modules ?: return@LaunchedEffect
        check = null
        check = ModuleUpdates.check(modules)
    }

    removing?.let { module ->
        PopupDialog(
            onDismissRequest = { removing = null },
            icon = RemixIcons.Delete,
            iconTint = palette.danger,
            title = str(R.string.modules_remove),
            message = str(R.string.modules_remove_confirm, module.name),
            confirmLabel = str(R.string.modules_remove),
            confirmIsDestructive = true,
            onConfirm = {
                removing = null
                edit { RootModules.setRemoval(it, module.id, true) }
            },
            dismissLabel = str(R.string.membership_logout_cancel),
        )
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val current = list
        if (current == null) {
            LoadingRows(6)
            return@Column
        }
        val result = check
        val updates = current.modules.mapNotNull { module ->
            result?.updates?.get(module.id)
                ?.takeIf { !module.pendingRemoval && !module.pendingUpdate && it.versionCode > module.versionCode }
                ?.let { module to it }
        }
        val canFlash = flash?.busy != true

        Group(
            title = current.manager ?: "Root",
            enterIndex = 0,
            action = {
                RefreshButton(result == null, str(R.string.modules_check_updates)) { checkRequest++ }
            },
        ) {
            GroupItem {
                val status = when {
                    result == null -> str(R.string.modules_checking_updates)
                    updates.isNotEmpty() -> str(R.string.modules_updates_found, updates.size)
                    result.failed > 0 -> str(R.string.modules_updates_failed, result.failed)
                    else -> str(R.string.modules_updates_none)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val warn = result != null && updates.isEmpty() && result.failed > 0
                    Icon(
                        when {
                            warn -> RemixIcons.CloudOff
                            updates.isNotEmpty() -> RemixIcons.Download
                            result == null -> RemixIcons.Search
                            else -> RemixIcons.CheckCircle
                        },
                        contentDescription = null,
                        tint = if (warn) palette.warning else palette.accent,
                        modifier = Modifier.size(22.dp),
                    )
                    RollingText(status, MaterialTheme.typography.bodyMedium, palette.textPrimary, Modifier.weight(1f))
                }
                LiquidButton(
                    onClick = { picker.launch(ZIP_TYPES) },
                    enabled = canFlash,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(str(if (flash?.phase == FlashPhase.CHECKING) R.string.flash_checking else R.string.flash_pick))
                }
                ExpandReveal(changed) {
                    LiquidOutlinedButton(onClick = onOpenPower, modifier = Modifier.fillMaxWidth()) {
                        Text(str(R.string.modules_open_power))
                    }
                }
                ExpandReveal(failed) {
                    Text(str(R.string.modules_failed), style = MaterialTheme.typography.bodySmall, color = palette.danger)
                }
            }
        }

        ExpandReveal(updates.isNotEmpty()) {
            Group(title = str(R.string.modules_updates_title), trailing = updates.size.toString()) {
                updates.forEach { (module, update) ->
                    key(module.id) {
                        UpdateRow(module, update, canFlash) { ModuleFlasher.downloadUpdate(context, module, update) }
                    }
                }
            }
        }

        if (current.modules.isEmpty()) {
            EmptyState(RemixIcons.Layers, str(R.string.modules_empty))
        } else {
            Group(title = str(R.string.modules_installed), trailing = current.modules.size.toString(), enterIndex = 1) {
                current.modules.forEach { module ->
                    key(module.id) {
                        ModuleRow(
                            module = module,
                            expanded = expanded == module.id,
                            onToggleExpand = { expanded = if (expanded == module.id) null else module.id },
                            onEnabledChange = { on -> edit { RootModules.setEnabled(it, module.id, on) } },
                            onRemove = {
                                if (module.pendingRemoval) edit { RootModules.setRemoval(it, module.id, false) }
                                else removing = module
                            },
                        )
                    }
                }
            }
            NoteText(str(R.string.modules_reboot_note))
        }
    }
}

@Composable
private fun UpdateRow(module: RootModule, update: ModuleUpdate, enabled: Boolean, onUpdate: () -> Unit) {
    val palette = LocalAetherPalette.current
    GroupItem {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    module.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${module.version.ifBlank { module.versionCode.toString() }}  →  ${update.version.ifBlank { update.versionCode.toString() }}",
                    style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
                )
            }
            LiquidButton(onClick = onUpdate, enabled = enabled) { Text(str(R.string.modules_update)) }
        }
    }
}

@Composable
private fun ModuleRow(
    module: RootModule,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    val palette = LocalAetherPalette.current
    val active = module.enabled && !module.pendingRemoval
    val tint by animateColorAsState(if (active) palette.accent else palette.textMuted, label = "moduleIcon")
    GroupItem(onClick = onToggleExpand) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(RemixIcons.Layers, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    module.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary,
                    maxLines = if (expanded) 3 else 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(module.version, module.author).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
                    maxLines = if (expanded) 3 else 1, overflow = TextOverflow.Ellipsis,
                )
                val pending = when {
                    module.pendingRemoval -> R.string.modules_pending_remove
                    module.pendingUpdate -> R.string.modules_pending_update
                    else -> null
                }
                if (pending != null) {
                    Text(str(pending), style = MaterialTheme.typography.labelMedium, color = palette.warning)
                }
            }
            AetherToggle(checked = module.enabled, onCheckedChange = onEnabledChange, enabled = !module.pendingRemoval)
        }
        ExpandReveal(expanded) {
            Column(Modifier.padding(start = 38.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (module.description.isNotBlank()) {
                    Text(module.description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                if (module.updateJson == null) {
                    Text(
                        str(R.string.modules_no_update_info),
                        style = MaterialTheme.typography.labelSmall, color = palette.textMuted,
                    )
                }
                TextButton(onClick = onRemove, modifier = Modifier.align(Alignment.End)) {
                    Text(
                        str(if (module.pendingRemoval) R.string.modules_remove_undo else R.string.modules_remove),
                        color = if (module.pendingRemoval) palette.accent else palette.danger,
                    )
                }
            }
        }
    }
}
