package com.aether.x.ui.tweak

import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.core.kernel.ModuleFlasher
import com.aether.x.core.kernel.FlashPhase
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.aether.x.R
import com.aether.x.core.kernel.RootModule
import com.aether.x.core.kernel.RootModuleList
import com.aether.x.core.kernel.RootModules
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.core.shell.ShellExecutor
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.components.SectionCard
import com.aether.x.ui.components.TweakSwitch
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.Spacing
import kotlinx.coroutines.launch

/** Sebagian pengelola berkas melaporkan .zip sebagai berkas biner umum. */
private val ZIP_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

/** Daftar modul Magisk, KernelSU, dan APatch. Semua perubahan baru berlaku setelah restart. */
@Composable
internal fun RootModulesScreen(onOpenPower: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val palette = LocalAetherPalette.current
    var list by remember { mutableStateOf<RootModuleList?>(null) }
    var changed by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<RootModule?>(null) }

    fun edit(action: suspend (ShellExecutor) -> Boolean) {
        scope.launch {
            val executor = PrivilegeManager.getExecutorAwaitingConnection()
            val ok = executor != null && action(executor)
            failed = !ok
            if (ok) changed = true
            if (executor != null) list = RootModules.list(executor)
        }
    }

    val context = LocalContext.current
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

    removing?.let { module ->
        PopupDialog(
            onDismissRequest = { removing = null },
            icon = RemixIcons.Delete,
            iconTint = palette.danger,
            title = stringResource(R.string.modules_remove),
            message = stringResource(R.string.modules_remove_confirm, module.name),
            confirmLabel = stringResource(R.string.modules_remove),
            confirmIsDestructive = true,
            onConfirm = {
                removing = null
                edit { RootModules.setRemoval(it, module.id, true) }
            },
            dismissLabel = stringResource(R.string.membership_logout_cancel),
        )
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        val current = list
        if (current == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Column
        }
        SectionCard(title = null, canCollapse = false) {
            Text(
                if (current.modules.isEmpty()) stringResource(R.string.modules_empty)
                else stringResource(R.string.modules_manager, current.manager ?: "Root", current.modules.size),
                style = MaterialTheme.typography.titleMedium,
            )
            Hint(stringResource(R.string.modules_reboot_note))
            if (failed) {
                Text(
                    stringResource(R.string.modules_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            LiquidButton(
                onClick = { picker.launch(ZIP_TYPES) },
                enabled = flash?.busy != true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(if (flash?.phase == FlashPhase.CHECKING) R.string.flash_checking else R.string.flash_pick))
            }
            if (changed) {
                LiquidOutlinedButton(onClick = onOpenPower, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.modules_open_power))
                }
            }
        }
        current.modules.forEach { module ->
            SectionCard(title = null, canCollapse = false) {
                TweakSwitch(
                    label = module.name,
                    description = listOf(module.version, module.author).filter { it.isNotBlank() }.joinToString(" · "),
                    checked = module.enabled,
                    onCheckedChange = { on -> edit { RootModules.setEnabled(it, module.id, on) } },
                    icon = RemixIcons.Layers,
                    enabled = !module.pendingRemoval,
                )
                if (module.description.isNotBlank()) Hint(module.description)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        when {
                            module.pendingRemoval -> stringResource(R.string.modules_pending_remove)
                            module.pendingUpdate -> stringResource(R.string.modules_pending_update)
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.warning,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            if (module.pendingRemoval) edit { RootModules.setRemoval(it, module.id, false) }
                            else removing = module
                        },
                    ) {
                        Text(
                            stringResource(if (module.pendingRemoval) R.string.modules_remove_undo else R.string.modules_remove),
                            color = if (module.pendingRemoval) palette.accent else palette.danger,
                        )
                    }
                }
            }
        }
    }
}
