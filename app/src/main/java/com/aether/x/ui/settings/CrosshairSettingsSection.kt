package com.aether.x.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.core.overlay.CrosshairView
import com.aether.x.data.CrosshairStyle
import com.aether.x.ui.components.MenuItem
import com.aether.x.ui.components.PopMenu
import com.aether.x.ui.components.ExpandReveal
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.LocalHapticEnabled
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.RollingText
import com.aether.x.ui.components.SliderItem
import com.aether.x.ui.components.SwitchItem
import com.aether.x.ui.components.performIfEnabled
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val NUDGE_STEP = 6

private val crosshairColorPalette = listOf(
    0xFFFFFFFFL,
    0xFFB4DE9FL,
    0xFFFF3B30L,
    0xFFFF6B35L,
    0xFFF6C560L,
    0xFFFFD60AL,
    0xFF34C759L,
    0xFF00E5FFL,
    0xFF2F6FEDL,
    0xFF6F5BFFL,
    0xFFFF4FD8L,
    0xFFFF80ABL,
)

private data class StyleOption(val style: CrosshairStyle, val labelRes: Int)

private val styleOptions = listOf(
    StyleOption(CrosshairStyle.DOT, R.string.crosshair_style_dot),
    StyleOption(CrosshairStyle.PLUS, R.string.crosshair_style_plus),
    StyleOption(CrosshairStyle.CIRCLE_PLUS, R.string.crosshair_style_circle_plus),
    StyleOption(CrosshairStyle.TICK_CROSS, R.string.crosshair_style_tick_cross),
    StyleOption(CrosshairStyle.CIRCLE_DOT_TICKS, R.string.crosshair_style_circle_dot_ticks),
    StyleOption(CrosshairStyle.CIRCLE_CROSS_TICKS, R.string.crosshair_style_circle_cross_ticks),
    StyleOption(CrosshairStyle.BULLET, R.string.crosshair_style_bullet),
    StyleOption(CrosshairStyle.CROSS, R.string.crosshair_style_cross),
    StyleOption(CrosshairStyle.PLUS_GAP, R.string.crosshair_style_plus_gap),
    StyleOption(CrosshairStyle.X_SHAPE, R.string.crosshair_style_x),
    StyleOption(CrosshairStyle.CIRCLE, R.string.crosshair_style_circle),
    StyleOption(CrosshairStyle.CIRCLE_DOT, R.string.crosshair_style_circle_dot),
    StyleOption(CrosshairStyle.CROSS_DOT, R.string.crosshair_style_cross_dot),
    StyleOption(CrosshairStyle.T_SHAPE, R.string.crosshair_style_t_shape),
    StyleOption(CrosshairStyle.DIAMOND, R.string.crosshair_style_diamond),
    StyleOption(CrosshairStyle.SQUARE, R.string.crosshair_style_square),
    StyleOption(CrosshairStyle.CHEVRON, R.string.crosshair_style_chevron),
    StyleOption(CrosshairStyle.DOUBLE_RING, R.string.crosshair_style_double_ring),
)

@Composable
fun CrosshairSettingsSection(
    enabled: Boolean,
    style: CrosshairStyle,
    colorArgb: Long,
    sizeDp: Int,
    rotationDegrees: Int,
    offsetX: Int,
    offsetY: Int,
    overlayPermissionGranted: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onStyleChange: (CrosshairStyle) -> Unit,
    onColorChange: (Long) -> Unit,
    onSizeChange: (Int) -> Unit,
    onRotationChange: (Int) -> Unit,
    onNudgePosition: (dx: Int, dy: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAetherPalette.current
    var showColorPicker by remember { mutableStateOf(false) }

    Group(modifier = modifier, title = str(R.string.settings_kontrol_overlay), enterIndex = 3) {
        SwitchItem(
            label = str(R.string.crosshair_card_title),
            description = str(R.string.crosshair_card_subtitle),
            checked = enabled,
            onCheckedChange = { if (it && !overlayPermissionGranted) onRequestOverlayPermission() else onEnabledChange(it) },
            icon = RemixIcons.CenterFocusStrong,
        )
        ExpandReveal(!overlayPermissionGranted) {
            GroupItem(onClick = onRequestOverlayPermission) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(RemixIcons.WarningAmber, contentDescription = null, tint = palette.warning, modifier = Modifier.size(24.dp))
                    Text(
                        str(R.string.crosshair_permission_needed),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(RemixIcons.ChevronRight, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(20.dp))
                }
            }
        }
        ExpandReveal(enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PreviewStage(style, colorArgb, sizeDp, rotationDegrees)
                MenuItem(
                    label = str(R.string.crosshair_settings_gaya_crosshair),
                    value = str(styleOptions.firstOrNull { it.style == style }?.labelRes ?: R.string.crosshair_style_cross),
                ) { expanded, close ->
                    PopMenu(expanded, close, Modifier.width(312.dp)) {
                        StyleGrid(style) {
                            onStyleChange(it)
                            close()
                        }
                    }
                }
                ColorItem(colorArgb, onColorChange, onCustom = { showColorPicker = true })
                SliderItem(
                    label = str(R.string.crosshair_size_label),
                    description = "",
                    valueText = "$sizeDp px",
                    value = sizeDp.toFloat().coerceIn(12f, 80f),
                    range = 12f..80f,
                    onValueChange = { onSizeChange(it.roundToInt()) },
                    onValueChangeFinished = {},
                )
                SliderItem(
                    label = str(R.string.crosshair_settings_rotasi),
                    description = "",
                    valueText = "$rotationDegrees°",
                    value = rotationDegrees.toFloat().coerceIn(0f, 360f),
                    range = 0f..360f,
                    onValueChange = { onRotationChange(it.roundToInt()) },
                    onValueChangeFinished = {},
                )
                PositionItem(offsetX, offsetY, onNudgePosition)
            }
        }
    }

    if (showColorPicker) {
        CrosshairColorPickerDialog(
            initialColorArgb = colorArgb,
            onDismiss = { showColorPicker = false },
            onColorConfirmed = { picked ->
                onColorChange(picked)
                showColorPicker = false
            },
        )
    }
}

/** Pratinjau memakai view yang sama dengan overlay, jadi ukuran dan bentuknya persis seperti di game. */
@Composable
private fun PreviewStage(style: CrosshairStyle, colorArgb: Long, sizePx: Int, rotation: Int) {
    val reduceMotion = LocalReduceMotionEnabled.current
    val pop = remember { Animatable(1f) }
    LaunchedEffect(style, colorArgb) {
        if (!reduceMotion) {
            pop.snapTo(0.78f)
            pop.animateTo(1f, spring(0.4f, Spring.StiffnessMediumLow))
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2A3238), Color(0xFF12171A)))),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Lantai berperspektif tipis supaya crosshair terbaca seperti di layar game.
            val line = Color.White.copy(alpha = 0.07f)
            val horizon = size.height * 0.5f
            for (i in -6..6) {
                drawLine(line, Offset(center.x, horizon), Offset(center.x + i * size.width * 0.28f, size.height), 1.dp.toPx())
            }
            for (i in 0..5) {
                val t = i / 5f
                val y = horizon + (size.height - horizon) * t * t
                drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
        }
        AndroidView(
            factory = { CrosshairView(it) },
            update = {
                it.style = style
                it.colorArgb = colorArgb
                it.crosshairSizePx = sizePx.toFloat()
                it.rotationDegrees = rotation
            },
            modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StyleGrid(selected: CrosshairStyle, onSelect: (CrosshairStyle) -> Unit) {
    val palette = LocalAetherPalette.current
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 6,
    ) {
        styleOptions.forEach { option ->
            val isSelected = option.style == selected
            val label = str(option.labelRes)
            val container by animateColorAsState(if (isSelected) palette.accent else palette.surfaceAlt, label = "styleBg")
            val ink by animateColorAsState(if (isSelected) palette.onAccent else palette.textPrimary, label = "styleInk")
            val source = rememberPressScaleInteractionSource()
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .pressScale(source, 0.88f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(container)
                    .selectable(
                        selected = isSelected,
                        interactionSource = source,
                        indication = LocalIndication.current,
                        role = Role.RadioButton,
                        onClick = { onSelect(option.style) },
                    )
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(28.dp)) { StyleGlyph(option.style, ink) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorItem(colorArgb: Long, onSelect: (Long) -> Unit, onCustom: () -> Unit) {
    val palette = LocalAetherPalette.current
    val customLabel = str(R.string.crosshair_custom_color_title)
    val isCustom = crosshairColorPalette.none { it == colorArgb }
    val rainbow = remember {
        Brush.sweepGradient((0..360 step 60).map { Color.hsv(it.toFloat() % 360f, 0.85f, 1f) })
    }
    GroupItem {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                str(R.string.crosshair_settings_warna),
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
            )
            RollingText(hex(colorArgb), MaterialTheme.typography.labelLarge, palette.textSecondary)
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 7,
        ) {
            crosshairColorPalette.forEach { swatch ->
                val color = Color(swatch.toInt())
                Swatch(Brush.linearGradient(listOf(color, color)), color, swatch == colorArgb, hex(swatch)) { onSelect(swatch) }
            }
            Swatch(rainbow, if (isCustom) Color(colorArgb.toInt()) else null, isCustom, customLabel, onCustom)
            // Pengisi supaya baris terakhir tetap sejajar dengan baris di atasnya.
            repeat((7 - (crosshairColorPalette.size + 1) % 7) % 7) { Box(Modifier.size(SwatchSize)) }
        }
    }
}

private val SwatchSize = 42.dp

private fun hex(color: Long) = "#%06X".format(color.toInt() and 0xFFFFFF)

/** Warna terpilih mengecil ke dalam cincinnya sendiri. */
@Composable
private fun Swatch(ring: Brush, center: Color?, selected: Boolean, label: String, onClick: () -> Unit) {
    val palette = LocalAetherPalette.current
    val source = rememberPressScaleInteractionSource()
    val select by animateFloatAsState(
        if (selected) 1f else 0f,
        spring(0.5f, Spring.StiffnessMediumLow),
        label = "swatch",
    )
    Box(
        Modifier
            .size(SwatchSize)
            .pressScale(source, 0.86f)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f - 3.dp.toPx()
            drawCircle(ring, radius)
            drawCircle(palette.stroke, radius, style = Stroke(1.dp.toPx()))
            if (select > 0.01f) {
                drawCircle(palette.surface, (radius - 3.dp.toPx() * select).coerceAtLeast(0f), style = Stroke(3.dp.toPx() * select))
                if (center != null) drawCircle(center, (radius - 4.dp.toPx() * select).coerceAtLeast(0f))
            }
        }
        if (select > 0.01f && center != null) {
            Icon(
                RemixIcons.Check,
                contentDescription = null,
                tint = contrastingCheckTint(center),
                modifier = Modifier.size(18.dp).graphicsLayer { scaleX = select; scaleY = select; alpha = select.coerceIn(0f, 1f) },
            )
        }
    }
}

@Composable
private fun PositionItem(offsetX: Int, offsetY: Int, onNudge: (dx: Int, dy: Int) -> Unit) {
    val palette = LocalAetherPalette.current
    GroupItem {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(str(R.string.crosshair_settings_posisi_crosshair), style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                RollingText("X $offsetX · Y $offsetY", MaterialTheme.typography.titleMedium, palette.accent)
                Text(
                    str(R.string.crosshair_settings_tahan_arah_untuk_menggeser_lebih),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            Box(Modifier.size(156.dp).clip(CircleShape).background(palette.surfaceAlt)) {
                NudgeButton(0f, str(R.string.crosshair_move_up), Modifier.align(Alignment.TopCenter)) { onNudge(0, -NUDGE_STEP) }
                NudgeButton(90f, str(R.string.crosshair_move_right), Modifier.align(Alignment.CenterEnd)) { onNudge(NUDGE_STEP, 0) }
                NudgeButton(180f, str(R.string.crosshair_move_down), Modifier.align(Alignment.BottomCenter)) { onNudge(0, NUDGE_STEP) }
                NudgeButton(270f, str(R.string.crosshair_move_left), Modifier.align(Alignment.CenterStart)) { onNudge(-NUDGE_STEP, 0) }
                CenterButton(offsetX == 0 && offsetY == 0, Modifier.align(Alignment.Center)) { onNudge(-offsetX, -offsetY) }
            }
        }
    }
}

private val NudgeSize: Dp = 50.dp

/** Ketuk untuk satu langkah, tahan untuk terus bergeser. */
@Composable
private fun NudgeButton(angle: Float, label: String, modifier: Modifier, onNudge: () -> Unit) {
    val palette = LocalAetherPalette.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalHapticEnabled.current
    var held by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(onNudge)
    val push by animateFloatAsState(if (held) 1f else 0f, spring(0.45f, Spring.StiffnessMedium), label = "nudge")
    val tint by animateColorAsState(if (held) palette.accent else palette.textPrimary, label = "nudgeTint")
    LaunchedEffect(held) {
        if (!held) return@LaunchedEffect
        haptic.performIfEnabled(hapticEnabled, HapticFeedbackType.TextHandleMove)
        delay(350)
        while (true) {
            latest()
            delay(80)
        }
    }
    Box(
        modifier
            .size(NudgeSize)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick { latest(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    latest()
                    held = true
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        held = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            RemixIcons.ExpandLess,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(28.dp).graphicsLayer {
                rotationZ = angle
                val scale = 1f + 0.25f * push
                scaleX = scale
                scaleY = scale
            },
        )
    }
}

@Composable
private fun CenterButton(centered: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalAetherPalette.current
    val source = rememberPressScaleInteractionSource()
    val container by animateColorAsState(if (centered) palette.surface else palette.accent, label = "centerBg")
    val tint by animateColorAsState(if (centered) palette.textMuted else palette.onAccent, label = "centerTint")
    Box(
        modifier
            .size(48.dp)
            .pressScale(source, 0.86f)
            .clip(CircleShape)
            .background(container)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = !centered,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(RemixIcons.CenterFocusStrong, str(R.string.crosshair_move_center), tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun StyleGlyph(style: CrosshairStyle, color: Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension / 2.6f
        val thickness = 2.dp.toPx()

        when (style) {
            CrosshairStyle.CROSS -> {
                drawLine(color, Offset(cx - r, cy), Offset(cx + r, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy + r), thickness, StrokeCap.Round)
            }
            CrosshairStyle.PLUS -> {
                drawLine(color, Offset(cx - r, cy), Offset(cx + r, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy + r), thickness, StrokeCap.Round)
            }
            CrosshairStyle.BULLET -> {
                drawCircle(color, radius = r * 0.5f, center = Offset(cx, cy))
            }
            CrosshairStyle.PLUS_GAP -> {
                val gap = r * 0.35f
                drawLine(color, Offset(cx - r, cy), Offset(cx - gap, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + gap, cy), Offset(cx + r, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy - gap), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy + gap), Offset(cx, cy + r), thickness, StrokeCap.Round)
            }
            CrosshairStyle.X_SHAPE -> {
                val d = r * 0.7071f
                drawLine(color, Offset(cx - d, cy - d), Offset(cx + d, cy + d), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx - d, cy + d), Offset(cx + d, cy - d), thickness, StrokeCap.Round)
            }
            CrosshairStyle.DOT -> drawCircle(color, radius = thickness * 1.6f, center = Offset(cx, cy))
            CrosshairStyle.CIRCLE -> drawCircle(color, radius = r, center = Offset(cx, cy), style = Stroke(thickness))
            CrosshairStyle.CIRCLE_DOT -> {
                drawCircle(color, radius = r, center = Offset(cx, cy), style = Stroke(thickness))
                drawCircle(color, radius = thickness * 1.6f, center = Offset(cx, cy))
            }
            CrosshairStyle.CROSS_DOT -> {
                val gap = r * 0.35f
                drawLine(color, Offset(cx - r, cy), Offset(cx - gap, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + gap, cy), Offset(cx + r, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy - gap), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy + gap), Offset(cx, cy + r), thickness, StrokeCap.Round)
                drawCircle(color, radius = thickness * 1.4f, center = Offset(cx, cy))
            }
            CrosshairStyle.T_SHAPE -> {
                drawLine(color, Offset(cx - r, cy), Offset(cx + r, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy), Offset(cx, cy + r), thickness, StrokeCap.Round)
            }
            CrosshairStyle.DIAMOND -> {
                val gap = r * 0.3f
                val d = r * 0.7071f
                val gapD = gap * 0.7071f
                drawLine(color, Offset(cx - gapD, cy - gapD), Offset(cx - d, cy - d), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx - d, cy - d), Offset(cx, cy - r), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r), Offset(cx + d, cy - d), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + d, cy - d), Offset(cx + gapD, cy - gapD), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + gapD, cy + gapD), Offset(cx + d, cy + d), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + d, cy + d), Offset(cx, cy + r), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy + r), Offset(cx - d, cy + d), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx - d, cy + d), Offset(cx - gapD, cy + gapD), thickness, StrokeCap.Round)
            }
            CrosshairStyle.SQUARE -> {
                val s = r * 0.85f
                val corner = s * 0.5f
                drawLine(color, Offset(cx - s, cy - s), Offset(cx - s + corner, cy - s), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx - s, cy - s), Offset(cx - s, cy - s + corner), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + s, cy - s), Offset(cx + s - corner, cy - s), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + s, cy - s), Offset(cx + s, cy - s + corner), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx - s, cy + s), Offset(cx - s + corner, cy + s), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx - s, cy + s), Offset(cx - s, cy + s - corner), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + s, cy + s), Offset(cx + s - corner, cy + s), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + s, cy + s), Offset(cx + s, cy + s - corner), thickness, StrokeCap.Round)
            }
            CrosshairStyle.CHEVRON -> {
                val gap = r * 0.35f
                val arm = r * 0.45f
                val tip = r * 0.9f
                drawLine(color, Offset(cx - arm, cy - tip), Offset(cx, cy - gap), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - gap), Offset(cx + arm, cy - tip), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx - arm, cy + tip), Offset(cx, cy + gap), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy + gap), Offset(cx + arm, cy + tip), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx - tip, cy - arm), Offset(cx - gap, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx - gap, cy), Offset(cx - tip, cy + arm), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + tip, cy - arm), Offset(cx + gap, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + gap, cy), Offset(cx + tip, cy + arm), thickness, StrokeCap.Round)
            }
            CrosshairStyle.DOUBLE_RING -> {
                drawCircle(color, radius = r, center = Offset(cx, cy), style = Stroke(thickness))
                drawCircle(color, radius = r * 0.55f, center = Offset(cx, cy), style = Stroke(thickness))
            }
            CrosshairStyle.CIRCLE_PLUS -> {
                drawCircle(color, radius = r, center = Offset(cx, cy), style = Stroke(thickness))
                val armInner = r * 0.15f
                drawLine(color, Offset(cx - r * 0.75f, cy), Offset(cx - armInner, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + armInner, cy), Offset(cx + r * 0.75f, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r * 0.75f), Offset(cx, cy - armInner), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy + armInner), Offset(cx, cy + r * 0.75f), thickness, StrokeCap.Round)
            }
            CrosshairStyle.TICK_CROSS -> {
                val tickInner = r * 0.45f
                drawLine(color, Offset(cx - r, cy), Offset(cx - tickInner, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + tickInner, cy), Offset(cx + r, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy - tickInner), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy + tickInner), Offset(cx, cy + r), thickness, StrokeCap.Round)
            }
            CrosshairStyle.CIRCLE_DOT_TICKS -> {
                drawCircle(color, radius = r * 0.7f, center = Offset(cx, cy), style = Stroke(thickness))
                drawCircle(color, radius = thickness * 1.2f, center = Offset(cx, cy))
                val tickStart = r * 0.7f + thickness * 0.4f
                drawLine(color, Offset(cx - r, cy), Offset(cx - tickStart, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + tickStart, cy), Offset(cx + r, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy - tickStart), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy + tickStart), Offset(cx, cy + r), thickness, StrokeCap.Round)
            }
            CrosshairStyle.CIRCLE_CROSS_TICKS -> {
                drawCircle(color, radius = r * 0.7f, center = Offset(cx, cy), style = Stroke(thickness))
                drawLine(color, Offset(cx - r * 0.7f, cy), Offset(cx + r * 0.7f, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r * 0.7f), Offset(cx, cy + r * 0.7f), thickness, StrokeCap.Round)
                val tickStart2 = r * 0.7f + thickness * 0.4f
                drawLine(color, Offset(cx - r, cy), Offset(cx - tickStart2, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx + tickStart2, cy), Offset(cx + r, cy), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy - tickStart2), thickness, StrokeCap.Round)
                drawLine(color, Offset(cx, cy + tickStart2), Offset(cx, cy + r), thickness, StrokeCap.Round)
            }
        }
    }
}

/**
 * Komponen D-Pad murni (tanpa ring rotasi) agar UI lebih terfokus
 */

private fun contrastingCheckTint(background: Color): Color {
    val luminance = 0.299f * background.red + 0.587f * background.green + 0.114f * background.blue
    return if (luminance > 0.6f) Color.Black else Color.White
}
