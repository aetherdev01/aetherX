package com.aether.x.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.aether.x.ui.icons.RemixIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .aetherCardSurface(shape = shape, accent = accent)
            .padding(Spacing.card),
        verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
    ) {
        if (title != null) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(enabled = collapsible) { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (watermarkIcon != null) {
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(watermarkIcon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (collapsible) {
                    Icon(
                        if (expanded) RemixIcons.ExpandLess else RemixIcons.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (!collapsible || expanded) {
            content()
        }
    }
}

/** true = card berjudul tampil sebagai baris menu yang dibuka dengan ketukan (layar Pengaturan). */
val LocalCollapsibleCards = compositionLocalOf { false }
