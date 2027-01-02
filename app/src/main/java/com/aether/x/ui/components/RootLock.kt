package com.aether.x.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette

/**
 * null = kontrol bisa dipakai. Selain itu = kontrol terkunci karena belum ada root, dan isinya
 * membuka penjelasan "butuh root". Kontrol bersama membacanya sendiri dan tidak pernah memanggil
 * callback-nya selama terkunci.
 */
val LocalRootLock = compositionLocalOf<(() -> Unit)?> { null }

/** Mengunci semua kontrol root di dalam [content] selama [locked], lengkap dengan dialog penjelasannya. */
@Composable
fun RootLockHost(locked: Boolean, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val show = remember { { open = true } }
    CompositionLocalProvider(LocalRootLock provides if (locked) show else null, content = content)
    if (locked && open) RootNeededDialog { open = false }
}

@Composable
private fun RootNeededDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val status by PrivilegeManager.status.collectAsStateWithLifecycle()
    var asked by remember { mutableStateOf(false) }
    PopupDialog(
        onDismissRequest = onDismiss,
        icon = RemixIcons.Lock,
        title = str(R.string.root_lock_title),
        message = str(
            when {
                status.checkingRoot -> R.string.root_lock_checking
                asked -> R.string.root_lock_failed
                else -> R.string.root_lock_desc
            },
        ),
        confirmLabel = str(R.string.game_profile_request_root),
        onConfirm = {
            if (!status.checkingRoot) {
                asked = true
                PrivilegeManager.requestRoot(context)
            }
        },
        dismissLabel = str(R.string.root_lock_close),
    )
}

/** Pemberitahuan di atas halaman yang terkunci. Tidak tampil kalau root sudah ada. */
@Composable
fun RootLockBanner(modifier: Modifier = Modifier) {
    val lock = LocalRootLock.current ?: return
    val status by PrivilegeManager.status.collectAsStateWithLifecycle()
    val palette = LocalAetherPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(palette.accentContainer)
            .clickable(role = Role.Button, onClick = lock)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ItemIcon(RemixIcons.Lock, palette.onAccent, palette.accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                str(R.string.root_lock_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Text(str(R.string.root_lock_banner), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        if (status.checkingRoot) {
            CircularProgressIndicator(Modifier.size(20.dp), color = palette.accent, strokeWidth = 2.dp)
        } else {
            Icon(RemixIcons.ChevronRight, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
        }
    }
}

/** Pengganti switch, pilihan, atau slider yang terkunci: nama fiturnya terbaca, tetapi tidak bisa dinyalakan. */
@Composable
fun LockedItem(
    label: String,
    description: String?,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    shape: Shape = RoundedCornerShape(6.dp),
    plain: Boolean = false,
) {
    val palette = LocalAetherPalette.current
    val lock = LocalRootLock.current ?: {}
    val state = str(R.string.root_lock_state)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (plain) Modifier else Modifier.background(palette.surface))
            .clickable(role = Role.Button, onClick = lock)
            .semantics { stateDescription = state }
            .heightIn(min = 48.dp)
            .padding(horizontal = if (plain) 0.dp else 16.dp, vertical = if (plain) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) ItemIcon(icon, palette.textMuted, palette.surfaceAlt)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = palette.textSecondary)
            if (!description.isNullOrBlank()) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
            }
        }
        LockBadge()
    }
}

@Composable
fun LockBadge(modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    Box(modifier.size(32.dp).clip(CircleShape).background(palette.surfaceAlt), contentAlignment = Alignment.Center) {
        Icon(RemixIcons.Lock, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(16.dp))
    }
}

/** Menutup kontrol khusus (penggeser, tab) dengan lapisan yang menangkap semua sentuhan selama terkunci. */
@Composable
fun RootLockedOverlay(label: String, shape: Shape, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val lock = LocalRootLock.current
    Box(modifier) {
        Box(
            if (lock == null) Modifier
            else Modifier
                .graphicsLayer { alpha = 0.45f }
                .clearAndSetSemantics {}
                .onPreviewKeyEvent { it.key == Key.Enter || it.key == Key.DirectionCenter || it.key == Key.Spacebar },
        ) { content() }
        if (lock != null) {
            val state = str(R.string.root_lock_state)
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .clickable(role = Role.Button, onClick = lock)
                    .semantics {
                        contentDescription = label
                        stateDescription = state
                    }
                    .padding(end = 12.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { LockBadge() }
        }
    }
}
