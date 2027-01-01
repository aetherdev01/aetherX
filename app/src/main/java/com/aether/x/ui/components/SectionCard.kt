package com.aether.x.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalReduceMotionEnabled
import com.aether.x.ui.theme.Spacing

/**
 * Surface kartu bersama AetherX. Semua layar fitur memakai ini supaya
 * radius, border, padding, dan jarak teks identik.
 *
 * v3.6:
 *  - [accent] — tiap kartu boleh punya warna sendiri (default = warna aksen
 *    tema) yang dipakai untuk chip ikon judul (dan garis tepi gaya OUTLINE).
 *  - Gaya permukaan mengikuti pilihan user (kaca/solid/garis/lembut) lewat
 *    [aetherCardSurface]; warna card sengaja netral/kalem, bukan gradasi
 *    berwarna di tiap card.
 *  - Jarak konsisten dari token [Spacing]: padding dalam [Spacing.card],
 *    judul -> isi [Spacing.cardGap].
 *  - Dekorasi (gradient + ikon watermark) dibuat sesederhana mungkin agar
 *    ringan saat banyak kartu di-scroll.
 */
@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    watermarkIcon: ImageVector? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    canCollapse: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    val collapsible = LocalCollapsibleCards.current && canCollapse && title != null
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    val showContent = !collapsible || expanded
    val reduceMotion = LocalReduceMotionEnabled.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "cardChevron",
    )

    // Kartu sudah di-clip oleh aetherCardSurface, jadi ripple header ikut lengkung sudut kartu.
    Column(modifier = modifier.fillMaxWidth().aetherCardSurface(shape = shape, accent = accent)) {
        if (title != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = collapsible, role = Role.Button) { expanded = !expanded }
                    .padding(
                        start = Spacing.xl,
                        end = Spacing.xl,
                        top = Spacing.xl,
                        bottom = if (collapsible) Spacing.xl else Spacing.cardGap,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (watermarkIcon != null) {
                    IconBadge(
                        watermarkIcon,
                        shape = RoundedCornerShape(16.dp),
                        size = 44.dp,
                        container = accent.copy(alpha = 0.16f),
                        tint = accent,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (collapsible) {
                    Icon(
                        RemixIcons.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showContent,
            enter = if (reduceMotion) EnterTransition.None else
                expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(260, delayMillis = 60)),
            exit = if (reduceMotion) ExitTransition.None else
                shrinkVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(140)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = Spacing.xl,
                        end = Spacing.xl,
                        top = if (title == null) Spacing.xl else Spacing.line,
                        bottom = Spacing.xl,
                    ),
                verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
                content = content,
            )
        }
    }
}

/** true = card berjudul tampil sebagai baris menu yang dibuka dengan ketukan (layar Pengaturan). */
val LocalCollapsibleCards = compositionLocalOf { false }
