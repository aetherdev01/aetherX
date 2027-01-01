package com.aether.x.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.LevelBar
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.RollingText
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import java.util.Locale

/** Pemakaian RAM dan tombol pembersihnya. Tidak tampil kalau modul native gagal dimuat. */
@Composable
fun RamCleanerCard(enterIndex: Int = 0, viewModel: RamCleanerViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (!state.available) return
    val palette = LocalAetherPalette.current
    val usedPercent = state.snapshot?.usedPercent
    val usedKb = state.snapshot?.usedKb
    val totalKb = state.snapshot?.totalKb

    Group(
        title = str(R.string.ram_cleaner_title),
        trailing = usedPercent?.let { str(R.string.ram_cleaner_percent_format, it.toInt()) },
        enterIndex = enterIndex,
    ) {
        GroupItem {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    RollingText(
                        when {
                            state.snapshot == null -> str(R.string.ram_cleaner_loading)
                            usedKb != null && totalKb != null ->
                                str(R.string.ram_cleaner_usage_format, formatKbShort(usedKb), formatKbShort(totalKb))
                            else -> str(R.string.ram_cleaner_usage_unknown)
                        },
                        MaterialTheme.typography.titleSmall,
                        palette.textPrimary,
                    )
                    state.lastFreedLabel?.let {
                        Text(
                            str(R.string.ram_cleaner_last_freed_format, it),
                            style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
                        )
                    }
                }
                LiquidButton(onClick = viewModel::boostRam, enabled = !state.boosting) {
                    if (state.boosting) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(RemixIcons.CleaningServices, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        Text(str(R.string.app_manager_clear_cache_confirm_action), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (usedPercent != null) {
                LevelBar(
                    usedPercent / 100f, Modifier.fillMaxWidth(),
                    color = if (usedPercent >= 90f) palette.danger else palette.accent,
                )
            }
        }
    }
}

private fun formatKbShort(kb: Float): String {
    val gb = kb / 1024f / 1024f
    return if (gb >= 1f) String.format(Locale.US, "%.1f GB", gb) else String.format(Locale.US, "%.0f MB", kb / 1024f)
}
