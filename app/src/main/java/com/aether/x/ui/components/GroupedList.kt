package com.aether.x.ui.components

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.State
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette

/*
 * Daftar berkelompok: satu grup = satu blok membulat, isinya baris selebar penuh.
 * Jarak tepi layar hanya diberikan pemanggil ([PageEdge]); baris tidak boleh dibungkus kartu lagi.
 */

/** Jarak tepi layar satu-satunya untuk halaman berisi grup. */
val PageEdge = 12.dp
private val RowInset = 16.dp
private val GroupCorner = 24.dp
private val InnerCorner = 6.dp

/** Bentuk baris di LazyColumn, tempat satu grup tidak bisa dibungkus satu Column. */
fun groupItemShape(index: Int, lastIndex: Int): Shape {
    val top = if (index == 0) GroupCorner else InnerCorner
    val bottom = if (index == lastIndex) GroupCorner else InnerCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
fun GroupTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val palette = LocalAetherPalette.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = RowInset, end = if (action == null) RowInset else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) RollingText(trailing, MaterialTheme.typography.labelMedium, palette.textSecondary)
        action?.invoke()
    }
}

/** [enterIndex] negatif = tanpa animasi masuk sendiri, untuk grup yang sudah ikut bergerak bersama induknya. */
@Composable
fun Group(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: String? = null,
    enterIndex: Int = 0,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().then(if (enterIndex < 0) Modifier else Modifier.cardEnterAnimation(enterIndex))) {
        if (title != null) GroupTitle(title, trailing = trailing, action = action)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(GroupCorner)),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

/** Satu baris atau blok isi di dalam [Group]. */
@Composable
fun GroupItem(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(InnerCorner),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LocalAetherPalette.current.surface)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = RowInset, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun ItemText(label: String, description: String?, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
        if (!description.isNullOrBlank()) {
            Text(description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
    }
}

/** Petak ikon di awal baris, seukuran dan sebentuk di semua layar. */
@Composable
fun ItemIcon(icon: ImageVector, tint: Color, container: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(container),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
}

/** Baris yang membuka halaman lain atau menjalankan satu aksi. */
@Composable
fun LinkItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    trailing: String? = null,
    chevron: Boolean = true,
) {
    val palette = LocalAetherPalette.current
    val source = rememberPressScaleInteractionSource()
    val enabledAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(InnerCorner))
            .background(palette.surface)
            .clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .graphicsLayer { alpha = enabledAlpha }
            .padding(horizontal = RowInset, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ItemIcon(icon, palette.accent, palette.accentContainer, Modifier.pressScale(source, 0.86f))
        ItemText(label, description, Modifier.weight(1f))
        if (trailing != null) RollingText(trailing, MaterialTheme.typography.labelLarge, palette.textSecondary)
        if (chevron) Icon(RemixIcons.ChevronRight, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(20.dp))
    }
}

/** Seluruh baris bisa diketuk, bukan hanya switch-nya. */
@Composable
fun SwitchItem(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    if (LocalRootLock.current != null) {
        LockedItem(label, description, modifier, icon)
        return
    }
    val palette = LocalAetherPalette.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalHapticEnabled.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val source = rememberPressScaleInteractionSource()
    val tint by animateColorAsState(if (checked) palette.onAccent else palette.textMuted, label = "switchIcon")
    val tile by animateColorAsState(if (checked) palette.accent else palette.surfaceAlt, label = "switchTile")
    val iconScale by animateFloatAsState(
        if (checked) 1.06f else 1f,
        if (reduceMotion) snap() else spring(0.4f, Spring.StiffnessMedium),
        label = "switchIconScale",
    )
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(InnerCorner))
            .background(palette.surface)
            .activationWave(checked)
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Switch,
            ) {
                haptic.performIfEnabled(hapticEnabled, HapticFeedbackType.LongPress)
                onCheckedChange(it)
            }
            .padding(horizontal = RowInset, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ItemIcon(icon, tint, tile, Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale })
        ItemText(label, description, Modifier.weight(1f))
        AetherToggle(checked = checked, onCheckedChange = null, interactionSource = source)
    }
}

/**
 * Baris yang membuka [PopMenu]. [value] = pilihan sekarang; [menu] menerima status terbuka dan cara menutupnya.
 * [plain] untuk baris di dalam kartu yang sudah punya latar dan jarak tepi sendiri.
 */
@Composable
fun MenuItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    plain: Boolean = false,
    menu: @Composable (expanded: Boolean, close: () -> Unit) -> Unit,
) {
    if (LocalRootLock.current != null) {
        LockedItem(label, description, modifier, icon, plain = plain)
        return
    }
    val palette = LocalAetherPalette.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalHapticEnabled.current
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (plain) 14.dp else InnerCorner))
            .then(if (plain) Modifier else Modifier.background(palette.surface))
            .clickable(enabled = enabled, role = Role.DropdownList) {
                haptic.performIfEnabled(hapticEnabled, HapticFeedbackType.LongPress)
                expanded = true
            }
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .padding(horizontal = if (plain) 0.dp else RowInset, vertical = if (plain) 6.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) ItemIcon(icon, palette.accent, palette.accentContainer)
        ItemText(label, description, Modifier.weight(1f))
        MenuValue(value) { menu(expanded) { expanded = false } }
    }
}

@Composable
fun ExpandReveal(visible: Boolean, content: @Composable () -> Unit) {
    val reduceMotion = LocalReduceMotionEnabled.current
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) EnterTransition.None else
            expandVertically(spring(0.82f, Spring.StiffnessMediumLow)) + fadeIn(tween(240, delayMillis = 60)),
        exit = if (reduceMotion) ExitTransition.None else
            shrinkVertically(spring(1f, Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
    ) { content() }
}

/** Pilihan berupa chip; semua opsi terlihat sekaligus tanpa menu melayang. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalAetherPalette.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalHapticEnabled.current
    val reduceMotion = LocalReduceMotionEnabled.current
    FlowRow(
        modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val container by animateColorAsState(if (isSelected) palette.accent else palette.surfaceAlt, label = "chipBg")
            val content by animateColorAsState(if (isSelected) palette.onAccent else palette.textPrimary, label = "chipText")
            val source = rememberPressScaleInteractionSource()
            val pop by animateFloatAsState(
                if (isSelected && !reduceMotion) 1.05f else 1f,
                spring(0.35f, Spring.StiffnessMedium),
                label = "chipPop",
            )
            Box(
                Modifier
                    .graphicsLayer { scaleX = pop; scaleY = pop }
                    .pressScale(source, 0.92f)
                    .clip(CircleShape)
                    .background(container)
                    .toggleable(
                        value = isSelected,
                        interactionSource = source,
                        indication = LocalIndication.current,
                        enabled = enabled,
                        role = Role.RadioButton,
                    ) {
                        if (!isSelected) {
                            haptic.performIfEnabled(hapticEnabled, HapticFeedbackType.LongPress)
                            onSelect(option)
                        }
                    }
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(optionLabel(option), style = MaterialTheme.typography.labelLarge, color = content) }
        }
    }
}

@Composable
fun <T> ChoiceItem(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    plain: Boolean = false,
) {
    MenuItem(label, optionLabel(selected), modifier, description, icon, enabled, plain) { expanded, close ->
        OptionMenu(expanded, close, options, selected, optionLabel, onSelect)
    }
}

@Composable
fun SliderItem(
    label: String,
    description: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    if (LocalRootLock.current != null) {
        LockedItem(label, description, modifier)
        return
    }
    val palette = LocalAetherPalette.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalHapticEnabled.current
    GroupItem(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ItemText(label, description, Modifier.weight(1f))
            RollingText(valueText, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), palette.accent)
        }
        AetherSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            onValueChangeFinished = {
                haptic.performIfEnabled(hapticEnabled, HapticFeedbackType.LongPress)
                onValueChangeFinished()
            },
        )
    }
}

@Composable
fun InfoItem(label: String, value: String, icon: ImageVector? = null, iconTint: Color = LocalAetherPalette.current.accent) {
    val palette = LocalAetherPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(InnerCorner))
            .background(palette.surface)
            .padding(horizontal = RowInset, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Angka utama berjajar tanpa kotak di sekelilingnya. */
@Composable
fun StatRow(vararg stats: Pair<String, String>, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        stats.forEach { (label, value) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                RollingText(
                    value,
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    palette.textPrimary,
                )
                Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, maxLines = 2)
            }
        }
    }
}

/** Teks nilai yang bergulir saat berubah. */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    if (LocalReduceMotionEnabled.current) {
        Text(text, modifier, color = color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            (slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(220))) togetherWith
                (slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(120)))
        },
        label = "rollingText",
    ) { Text(it, color = color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Baca nilainya di fase draw/layer supaya animasi tidak memicu recompose. */
@Composable
internal fun animatedFractionState(target: Float): State<Float> = animateFloatAsState(
    target.coerceIn(0f, 1f),
    if (LocalReduceMotionEnabled.current) snap() else spring(0.8f, Spring.StiffnessLow),
    label = "fraction",
)

@Composable
fun GaugeRing(
    fraction: Float,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    stroke: Dp = 8.dp,
    color: Color = LocalAetherPalette.current.accent,
    content: @Composable BoxScope.() -> Unit,
) {
    val animated = animatedFractionState(fraction)
    Box(
        modifier.size(size).drawBehind {
            val shown = animated.value.coerceIn(0f, 1f)
            val line = Stroke(stroke.toPx(), cap = StrokeCap.Round)
            val corner = Offset(line.width / 2, line.width / 2)
            val arc = Size(this.size.width - line.width, this.size.height - line.width)
            drawArc(color.copy(alpha = 0.16f), 0f, 360f, false, corner, arc, style = line)
            if (shown > 0.005f) drawArc(color, -90f, 360f * shown, false, corner, arc, style = line)
        },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
fun LevelBar(fraction: Float, modifier: Modifier = Modifier, color: Color = LocalAetherPalette.current.accent) {
    val animated = animatedFractionState(fraction)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)).drawBehind {
            val width = size.width * animated.value.coerceIn(0f, 1f)
            val left = if (rtl) size.width - width else 0f
            drawRoundRect(color, Offset(left, 0f), Size(width, size.height), CornerRadius(size.height / 2f))
        },
    )
}

/** Tombol muat ulang; ikonnya berputar selama [loading]. */
@Composable
fun RefreshButton(loading: Boolean, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = !loading, modifier = Modifier.pressBounce()) {
        val spin = loading && !LocalReduceMotionEnabled.current
        val angle = if (spin) {
            rememberInfiniteTransition(label = "refresh").animateFloat(
                0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "refreshAngle",
            )
        } else null
        Icon(
            RemixIcons.Refresh, description, tint = LocalAetherPalette.current.accent,
            modifier = Modifier.graphicsLayer { rotationZ = angle?.value ?: 0f },
        )
    }
}

/**
 * Alpha berdenyut untuk kerangka muat dan titik "sedang berjalan"; null saat "Kurangi animasi".
 * Baca nilainya di fase draw/layer supaya denyut tidak memicu recompose di tiap frame.
 */
@Composable
internal fun pulseAlphaState(from: Float = 0.35f): State<Float>? {
    if (LocalReduceMotionEnabled.current) return null
    return rememberInfiniteTransition(label = "pulse").animateFloat(
        from, 1f, infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "pulseAlpha",
    )
}

@Composable
fun LoadingRows(count: Int = 5, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    val pulse = pulseAlphaState(0.4f)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(GroupCorner)).graphicsLayer { alpha = pulse?.value ?: 1f },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(count) { index ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(InnerCorner)).background(palette.surface).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(palette.surfaceAlt))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(0.45f + 0.1f * (index % 3)).height(12.dp).clip(CircleShape).background(palette.surfaceAlt))
                    Box(Modifier.fillMaxWidth(0.8f).height(10.dp).clip(CircleShape).background(palette.surfaceAlt))
                }
            }
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp).cardEnterAnimation(0),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBadge(icon, size = 64.dp)
        Text(
            text, style = MaterialTheme.typography.bodyMedium,
            color = LocalAetherPalette.current.textSecondary, textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(RemixIcons.Search, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = palette.surface,
            unfocusedContainerColor = palette.surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
fun NoteText(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.bodySmall,
        color = LocalAetherPalette.current.textMuted,
        modifier = modifier.padding(horizontal = RowInset),
    )
}
