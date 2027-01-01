package com.aether.x.ui.tweak

import com.aether.x.ui.components.pressBounce
import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.buildprop.BuildPropBackup
import com.aether.x.core.buildprop.BuildPropEntry
import com.aether.x.core.locale.str
import com.aether.x.ui.components.ChoiceChips
import com.aether.x.ui.components.EmptyState
import com.aether.x.ui.components.ExpandReveal
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LiquidPillOption
import com.aether.x.ui.components.LiquidPillTabs
import com.aether.x.ui.components.LoadingRows
import com.aether.x.ui.components.NoteText
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.components.SearchField
import com.aether.x.ui.components.groupItemShape
import com.aether.x.ui.components.showAetherToast
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.AetherMonoFamily
import com.aether.x.ui.theme.LocalAetherPalette
import java.text.DateFormat
import java.util.Date

@Composable
fun BuildPropScreen(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    viewModel: BuildPropViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val palette = LocalAetherPalette.current
    var showBackups by remember { mutableStateOf(false) }
    var editingKey by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            context.showAetherToast(it)
            viewModel.consumeMessage()
        }
    }

    val partitions = state.snapshots.filter { it.exists }.map { it.partition }
    Column(modifier.fillMaxSize().imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (partitions.size in 2..4) {
            LiquidPillTabs(
                options = partitions.map { LiquidPillOption(it.displayLabel, RemixIcons.SdStorage) },
                selectedIndex = partitions.indexOf(state.selectedPartition),
                onSelect = { viewModel.selectPartition(partitions[it]) },
            )
        } else if (partitions.size > 4) {
            ChoiceChips(partitions, state.selectedPartition, { it.displayLabel }, viewModel::selectPartition)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(
                state.searchQuery, viewModel::updateSearchQuery,
                str(R.string.buildprop_search_hint), Modifier.weight(1f),
            )
            IconButton(onClick = { showBackups = true }, modifier = Modifier.pressBounce()) {
                Icon(RemixIcons.History, str(R.string.buildprop_backups_cd), tint = palette.accent)
            }
        }

        val entries = state.visibleEntries
        AnimatedContent(
            targetState = state.loading to state.selectedPartition,
            modifier = Modifier.weight(1f),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "buildpropList",
        ) { (loading, partition) ->
            // Partisi yang sedang keluar tidak boleh menggambar daftar partisi baru.
            if (loading || partition != state.selectedPartition) {
                LoadingRows(7)
                return@AnimatedContent
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding + 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "note") {
                    NoteText(str(R.string.buildprop_subtitle_updated), Modifier.padding(bottom = 10.dp))
                }
                if (entries.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            RemixIcons.Search,
                            str(if (partitions.isEmpty()) R.string.buildprop_no_partitions else R.string.buildprop_empty),
                        )
                    }
                }
                itemsIndexed(entries, key = { _, entry -> entry.key + entry.lineIndex }) { index, entry ->
                    val id = entry.key + entry.lineIndex
                    PropertyRow(
                        entry = entry,
                        modifier = Modifier.animateItem(),
                        shape = groupItemShape(index, entries.lastIndex),
                        editing = editingKey == id,
                        onToggle = { editingKey = if (editingKey == id) null else id },
                        onSave = {
                            editingKey = null
                            viewModel.requestEdit(entry, it)
                        },
                    )
                }
            }
        }
    }

    state.pendingEdit?.let { pending ->
        PopupDialog(
            onDismissRequest = viewModel::cancelPendingEdit,
            icon = RemixIcons.WarningAmber,
            iconTint = MaterialTheme.colorScheme.error,
            title = str(R.string.buildprop_confirm_edit_title),
            message = str(R.string.buildprop_confirm_edit_warning),
            confirmLabel = str(R.string.buildprop_confirm_edit_button),
            onConfirm = { viewModel.confirmEdit(activity) },
            confirmIsDestructive = true,
            dismissLabel = str(R.string.buildprop_action_cancel),
        ) {
            Text(
                str(R.string.buildprop_confirm_edit_diff_format, pending.entry.key, pending.entry.value, pending.newValue),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = AetherMonoFamily,
                color = palette.textSecondary,
            )
        }
    }

    state.pendingRestore?.let { backup ->
        PopupDialog(
            onDismissRequest = viewModel::cancelPendingRestore,
            icon = RemixIcons.History,
            title = str(R.string.buildprop_confirm_restore_title),
            message = if (backup.isSystemless) str(R.string.buildprop_confirm_restore_systemless_warning)
            else str(R.string.buildprop_confirm_restore_warning, backup.partition.displayLabel),
            confirmLabel = str(R.string.buildprop_confirm_restore_button),
            onConfirm = { viewModel.confirmRestore(activity) },
            dismissLabel = str(R.string.buildprop_action_cancel),
        )
    }

    if (showBackups) {
        BackupListDialog(
            backups = state.backupsForSelectedPartition,
            onRestore = {
                showBackups = false
                viewModel.requestRestore(it)
            },
            onDismiss = { showBackups = false },
        )
    }
}

/** Ketuk baris untuk membuka kolom edit di tempat. */
@Composable
private fun PropertyRow(
    entry: BuildPropEntry,
    modifier: Modifier,
    shape: Shape,
    editing: Boolean,
    onToggle: () -> Unit,
    onSave: (String) -> Unit,
) {
    val palette = LocalAetherPalette.current
    var draft by rememberSaveable(entry.key, entry.lineIndex, entry.value) { mutableStateOf(entry.value) }
    GroupItem(modifier, shape, onClick = onToggle) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                entry.key, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
                maxLines = if (editing) 3 else 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                entry.value.ifBlank { str(R.string.buildprop_value_empty) },
                style = MaterialTheme.typography.bodyMedium, fontFamily = AetherMonoFamily,
                color = if (entry.value.isBlank()) palette.textMuted else palette.textPrimary,
                maxLines = if (editing) 6 else 2, overflow = TextOverflow.Ellipsis,
            )
        }
        ExpandReveal(editing) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = AetherMonoFamily),
                    shape = MaterialTheme.shapes.large,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = {
                        draft = entry.value
                        onToggle()
                    }) { Text(str(R.string.buildprop_action_cancel)) }
                    LiquidButton(onClick = { onSave(draft) }, enabled = draft != entry.value) {
                        Icon(RemixIcons.Check, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        Text(str(R.string.buildprop_action_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupListDialog(
    backups: List<BuildPropBackup>,
    onRestore: (BuildPropBackup) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalAetherPalette.current
    PopupDialog(
        onDismissRequest = onDismiss,
        icon = RemixIcons.History,
        title = str(R.string.buildprop_backups_title),
        dismissLabel = str(R.string.buildprop_action_close),
        scrollableContent = true,
    ) {
        if (backups.isEmpty()) {
            Text(str(R.string.buildprop_backups_empty), color = palette.textSecondary)
            return@PopupDialog
        }
        Column(Modifier.fillMaxWidth()) {
            backups.forEach { backup ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(backup.timestampMillis)),
                            style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary,
                        )
                        Text(
                            str(if (backup.isSystemless) R.string.buildprop_backup_systemless else R.string.buildprop_backup_file),
                            style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
                        )
                    }
                    TextButton(onClick = { onRestore(backup) }, modifier = Modifier.pressBounce()) { Text(str(R.string.buildprop_action_restore)) }
                }
            }
        }
    }
}
