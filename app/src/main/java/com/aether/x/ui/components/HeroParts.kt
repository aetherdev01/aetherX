package com.aether.x.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.Spacing

/** Lingkaran konsentris halus di pojok kanan sebagai aksen visual. */
fun DrawScope.drawHeroRings(color: Color) {
    val center = Offset(size.width * 0.94f, size.height * 0.16f)
    repeat(4) { ring ->
        drawCircle(
            color = color.copy(alpha = 0.16f - ring * 0.035f),
            radius = (34 + ring * 30).dp.toPx(),
            center = center,
            style = Stroke(1.5.dp.toPx()),
        )
    }
}

/** Latar kartu utama tiap halaman: gradasi aksen dengan lingkaran halus. */
@Composable
fun Modifier.heroSurface(shape: Shape = RoundedCornerShape(32.dp)): Modifier {
    val palette = LocalAetherPalette.current
    return clip(shape)
        .background(Brush.linearGradient(listOf(palette.accentContainer, palette.surface)))
        .drawBehind { drawHeroRings(palette.accent) }
}

@Composable
fun HeroChip(icon: ImageVector, text: String) {
    val palette = LocalAetherPalette.current
    Row(
        Modifier.clip(CircleShape).background(palette.accent.copy(alpha = 0.14f)).padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = palette.accent, modifier = Modifier.size(15.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

@Composable
fun SectionHeading(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.padding(start = 6.dp, top = 8.dp),
    )
}

/** Petak aksi: seluruh petak bisa diketuk, [action] menjelaskan apa yang terjadi. */
@Composable
fun ActionTile(
    icon: ImageVector,
    title: String,
    description: String,
    action: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val source = rememberPressScaleInteractionSource()
    Column(
        modifier = modifier
            .pressScale(source)
            .aetherCardSurface(RoundedCornerShape(28.dp))
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(18.dp)
            .alpha(if (enabled) 1f else 0.5f),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        IconBadge(icon, size = 46.dp, shape = RoundedCornerShape(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.line)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onSurface)
            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        Text(action, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.primary)
    }
}
