package com.aether.x.ui.appmanager

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.appmanager.AppOrigin
import com.aether.x.core.appmanager.InstalledAppEntry
import com.aether.x.core.locale.str
import com.aether.x.ui.components.EmptyState
import com.aether.x.ui.components.ExpandReveal
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.GroupTitle
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.LiquidToggle
import com.aether.x.ui.components.LoadingRows
import com.aether.x.ui.components.NoteText
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.components.RefreshButton
import com.aether.x.ui.components.SearchField
import com.aether.x.ui.components.StatRow
import com.aether.x.ui.components.groupItemShape
import com.aether.x.ui.components.pulseAlpha
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette

@Composable
fun AppManagerScreen(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    viewModel: AppManagerViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity
    var pendingClearCache by remember { mutableStateOf<InstalledAppEntry?>(null) }
    var expandedPackage by rememberSaveable { mutableStateOf<String?>(null) }

    // Hasilnya sudah ditampilkan ViewModel sebagai toast; pesannya cukup dihabiskan.
    LaunchedEffect(state.message) { if (state.message != null) viewModel.consumeMessage() }

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(
                state.searchQuery, viewModel::onSearchQueryChange,
                str(R.string.app_manager_search_hint), Modifier.weight(1f),
            )
            RefreshButton(state.loading, str(R.string.app_manager_muat_ulang_daftar_aplikasi), viewModel::refresh)
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (state.loading) {
                item(key = "loading") { LoadingRows(7) }
                return@LazyColumn
            }
            item(key = "stats") {
                Group {
                    GroupItem {
                        StatRow(
                            str(R.string.app_manager_dikelola) to state.apps.size.toString(),
                            str(R.string.app_manager_dibekukan) to state.apps.count { it.isFrozen }.toString(),
                            str(R.string.app_manager_bloatware_metric) to
                                state.apps.count { it.origin == AppOrigin.KNOWN_BLOATWARE }.toString(),
                        )
                    }
                }
            }
            if (state.filteredApps.isEmpty()) {
                item(key = "empty") { EmptyState(RemixIcons.Apps, str(R.string.app_manager_empty)) }
                return@LazyColumn
            }
            listOf(
                AppOrigin.THIRD_PARTY to R.string.app_manager_section_third_party,
                AppOrigin.KNOWN_BLOATWARE to R.string.app_manager_section_bloatware,
            ).forEach { (origin, title) ->
                appGroup(
                    title = title,
                    apps = state.filteredApps.filter { it.origin == origin },
                    pendingPackage = state.pendingPackageName,
                    expandedPackage = expandedPackage,
                    onExpand = { expandedPackage = if (expandedPackage == it) null else it },
                    onToggle = { viewModel.toggleFreeze(it, activity) },
                    onForceStop = { viewModel.forceStopApp(it, activity) },
                    onClearCache = { pendingClearCache = it },
                )
            }
            item(key = "tip") { NoteText(str(R.string.app_manager_usage_tip), Modifier.padding(top = 12.dp)) }
        }
    }

    pendingClearCache?.let { entry ->
        PopupDialog(
            onDismissRequest = { pendingClearCache = null },
            icon = RemixIcons.DeleteSweep,
            title = str(R.string.app_manager_clear_cache_confirm_title),
            message = str(R.string.app_manager_clear_cache_confirm_desc, entry.label),
            confirmLabel = str(R.string.app_manager_clear_cache_confirm_action),
            onConfirm = {
                viewModel.clearCacheApp(entry, activity)
                pendingClearCache = null
            },
            dismissLabel = str(R.string.crosshair_custom_color_cancel),
        )
    }
}

private fun LazyListScope.appGroup(
    title: Int,
    apps: List<InstalledAppEntry>,
    pendingPackage: String?,
    expandedPackage: String?,
    onExpand: (String) -> Unit,
    onToggle: (InstalledAppEntry) -> Unit,
    onForceStop: (InstalledAppEntry) -> Unit,
    onClearCache: (InstalledAppEntry) -> Unit,
) {
    if (apps.isEmpty()) return
    item(key = "title_$title") {
        GroupTitle(str(title), Modifier.animateItem().padding(top = 10.dp), trailing = apps.size.toString())
    }
    itemsIndexed(apps, key = { _, app -> app.packageName }) { index, app ->
        AppRow(
            app = app,
            modifier = Modifier.animateItem(),
            shape = groupItemShape(index, apps.lastIndex),
            busy = app.packageName == pendingPackage,
            expanded = app.packageName == expandedPackage,
            onExpand = { onExpand(app.packageName) },
            onToggle = { onToggle(app) },
            onForceStop = { onForceStop(app) },
            onClearCache = { onClearCache(app) },
        )
    }
}

/** Ketuk baris untuk membuka tindakan; sakelar langsung membekukan atau mengaktifkan. */
@Composable
private fun AppRow(
    app: InstalledAppEntry,
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    busy: Boolean,
    expanded: Boolean,
    onExpand: () -> Unit,
    onToggle: () -> Unit,
    onForceStop: () -> Unit,
    onClearCache: () -> Unit,
) {
    val palette = LocalAetherPalette.current
    // Ikon memudar jadi abu-abu saat aplikasi dibekukan.
    val saturation by animateFloatAsState(if (app.isFrozen) 0f else 1f, label = "appSaturation")
    val labelColor by animateColorAsState(if (app.isFrozen) palette.textMuted else palette.textPrimary, label = "appLabel")
    GroupItem(modifier, shape, onClick = onExpand) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val busyAlpha = if (busy) pulseAlpha() else 1f
            Image(
                bitmap = app.icon,
                contentDescription = null,
                colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) }),
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer { alpha = (0.55f + 0.45f * saturation) * busyAlpha }
                    .clip(RoundedCornerShape(13.dp)),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    app.label, style = MaterialTheme.typography.titleSmall, color = labelColor,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (app.isFrozen) str(R.string.app_manager_status_frozen) else app.packageName,
                    style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            LiquidToggle(checked = !app.isFrozen, onCheckedChange = { onToggle() }, enabled = !busy)
        }
        ExpandReveal(expanded) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(RemixIcons.PowerSettingsNew, str(R.string.app_manager_action_force_stop), !busy, Modifier.weight(1f), onForceStop)
                ActionButton(RemixIcons.CleaningServices, str(R.string.app_manager_action_clear_cache), !busy, Modifier.weight(1f), onClearCache)
            }
        }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    LiquidOutlinedButton(
        onClick = onClick, modifier = modifier, enabled = enabled,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(16.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
