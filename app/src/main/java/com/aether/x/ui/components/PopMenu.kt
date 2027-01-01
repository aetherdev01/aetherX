package com.aether.x.ui.components

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette

private val MenuCorner = 20.dp
private val MenuRowHeight = 46.dp
/** Ruang di sekeliling menu supaya bayangannya tidak terpotong tepi jendela popup. */
private val ShadowRoom = 20.dp

/**
 * Menu melayang bergaya iOS: mengembang dari titik yang diketuk dan menyusut kembali ke sana.
 * Letakkan di dalam Box yang membungkus jangkarnya. Membuka ke atas kalau ruang di bawah kurang.
 */
@Composable
fun PopMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier.widthIn(200.dp, 290.dp).width(IntrinsicSize.Max),
    alignEnd: Boolean = true,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = expanded
    if (!visible.currentState && !visible.targetState) return

    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val transition = rememberTransition(visible, label = "popMenu")
    val scale by transition.animateFloat(
        { if (reduceMotion) snap() else if (targetState) spring(0.72f, 520f) else tween(170) },
        label = "popMenuScale",
    ) { if (it || reduceMotion) 1f else 0.25f }
    val alpha by transition.animateFloat(
        { if (reduceMotion) snap() else tween(if (targetState) 120 else 150) },
        label = "popMenuAlpha",
    ) { if (it) 1f else 0f }

    var origin by remember { mutableStateOf(TransformOrigin(if (alignEnd) 1f else 0f, 0f)) }
    val density = LocalDensity.current
    val position = remember(density, alignEnd) {
        with(density) {
            MenuPosition(ShadowRoom.roundToPx(), 8.dp.roundToPx(), alignEnd) { origin = it }
        }
    }
    val maxHeight = minOf(380f, LocalConfiguration.current.screenHeightDp * 0.5f).dp
    val shape = RoundedCornerShape(MenuCorner)

    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        // Saat menutup, sentuhan langsung diteruskan ke halaman di belakangnya.
        properties = PopupProperties(focusable = expanded),
    ) {
        Box(Modifier.padding(ShadowRoom)) {
            Column(
                modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                        transformOrigin = origin
                    }
                    .shadow(14.dp, shape)
                    .background(palette.surfaceRaised, shape)
                    .border(0.5.dp, palette.stroke, shape)
                    .clip(shape)
                    .heightIn(max = maxHeight)
                    .verticalScroll(scroll)
                    .padding(6.dp),
                content = content,
            )
        }
    }
}

/** [room] = bantalan bayangan di sekeliling isi popup, tidak dihitung sebagai bagian menu. */
private class MenuPosition(
    private val room: Int,
    private val gap: Int,
    private val alignEnd: Boolean,
    private val onOrigin: (TransformOrigin) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val width = popupContentSize.width - 2 * room
        val height = popupContentSize.height - 2 * room
        val below = anchorBounds.bottom + gap
        val above = anchorBounds.top - gap - height
        val opensDown = below + height + gap <= windowSize.height || above < gap
        val x = (if (alignEnd) anchorBounds.right - width else anchorBounds.left)
            .coerceIn(gap, maxOf(gap, windowSize.width - width - gap))
        val y = (if (opensDown) below else above)
            .coerceIn(gap, maxOf(gap, windowSize.height - height - gap))
        onOrigin(TransformOrigin(if (alignEnd) 1f else 0f, if (opensDown) 0f else 1f))
        return IntOffset(x - room, y - room)
    }
}

/** Satu baris menu. [checked] null = tindakan biasa tanpa ruang centang. */
@Composable
fun PopMenuItem(
    label: String,
    onClick: () -> Unit,
    checked: Boolean? = null,
    icon: ImageVector? = null,
    color: Color = LocalAetherPalette.current.textPrimary,
) {
    val palette = LocalAetherPalette.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalHapticEnabled.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MenuCorner - 6.dp))
            .selectable(selected = checked == true, role = if (checked != null) Role.RadioButton else Role.Button) {
                haptic.performIfEnabled(hapticEnabled, HapticFeedbackType.LongPress)
                onClick()
            }
            .heightIn(min = MenuRowHeight)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (checked != null) {
            Box(Modifier.size(20.dp)) {
                if (checked) Icon(RemixIcons.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (checked == true) FontWeight.SemiBold else FontWeight.Normal,
            color = color,
            modifier = Modifier.weight(1f),
        )
        if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
    }
}

/** Nilai sekarang di ujung kanan baris, sekaligus jangkar menunya. */
@Composable
internal fun MenuValue(value: String, menu: @Composable () -> Unit) {
    val palette = LocalAetherPalette.current
    Box {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            RollingText(value, MaterialTheme.typography.bodyMedium, palette.textSecondary, Modifier.widthIn(max = 150.dp))
            Icon(RemixIcons.UnfoldMore, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
        }
        menu()
    }
}

/** Isi [PopMenu] untuk memilih satu dari banyak opsi; pilihan sekarang langsung terlihat. */
@Composable
internal fun <T> OptionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    val rowHeight = with(LocalDensity.current) { MenuRowHeight.roundToPx() }
    // Dibuat ulang tiap menu dibuka, jadi daftar panjang selalu mulai di sekitar pilihan sekarang.
    var opened by remember { mutableStateOf(false) }
    var scroll by remember { mutableStateOf(ScrollState(0)) }
    if (expanded != opened) {
        if (expanded) scroll = ScrollState((options.indexOf(selected) - 2).coerceAtLeast(0) * rowHeight)
        opened = expanded
    }
    PopMenu(expanded, onDismiss, scroll = scroll) {
        options.forEach { option ->
            PopMenuItem(
                label = optionLabel(option),
                checked = option == selected,
                onClick = {
                    onDismiss()
                    if (option != selected) onSelect(option)
                },
            )
        }
    }
}
