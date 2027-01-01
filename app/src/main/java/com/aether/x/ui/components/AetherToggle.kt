package com.aether.x.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aether.x.ui.theme.LocalAetherPalette
import kotlin.math.tanh

/**
 * Sakelar dengan tombol yang memanjang saat ditekan dan saat berpindah sisi. Bisa diketuk atau
 * digeser. [onCheckedChange] null berarti hanya tampilan: sentuhan diurus baris pembungkusnya,
 * yang meneruskan [interactionSource] miliknya.
 */
@Composable
fun AetherToggle(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val pressed by interactionSource.collectIsPressedAsState()
    var dragging by remember { mutableStateOf(false) }
    var dragged by remember { mutableFloatStateOf(0f) }
    val dragSlop = with(LocalDensity.current) { 6.dp.toPx() }

    val dragTravel = with(LocalDensity.current) { 22.dp.toPx() }

    val position by animateFloatAsState(
        (if (checked) 1f else 0f) + if (dragging) dragged / dragTravel else 0f,
        if (reduceMotion) snap() else spring(if (dragging) 0.7f else 0.5f, if (dragging) 1400f else 380f),
        label = "togglePosition",
    )
    val press by animateFloatAsState(
        if (pressed || dragging) 1f else 0f,
        if (reduceMotion) snap() else spring(0.6f, Spring.StiffnessMedium),
        label = "togglePress",
    )
    val track by animateColorAsState(if (checked) palette.accent else palette.stroke, label = "toggleTrack")
    val thumb by animateColorAsState(if (checked) palette.onAccent else palette.textSecondary, label = "toggleThumb")

    val input = if (onCheckedChange == null) Modifier else Modifier
        .minimumInteractiveComponentSize()
        .toggleable(
            value = checked,
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        )
        .draggable(
            state = rememberDraggableState { dragged += it },
            orientation = Orientation.Horizontal,
            enabled = enabled,
            onDragStarted = { dragged = 0f; dragging = true },
            onDragStopped = {
                dragging = false
                if (!checked && dragged > dragSlop) onCheckedChange(true)
                if (checked && dragged < -dragSlop) onCheckedChange(false)
            },
        )

    Canvas(
        modifier.then(input).size(width = 52.dp, height = 30.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f },
    ) {
        drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2f))
        val inset = 4.dp.toPx()
        val held = press.coerceAtLeast(0f)
        val moving = (4f * position * (1f - position)).coerceIn(0f, 1f)
        val restSize = size.height - inset * 2f
        val thumbWidth = restSize + 6.dp.toPx() * held + 8.dp.toPx() * moving
        val left = inset + (size.width - inset * 2f - thumbWidth) * rubberEdge(position)
        // Saat ditahan tombol menjadi tetes kaca yang menonjol melewati jalur.
        drawLiquidThumb(
            center = Offset(left + thumbWidth / 2f, size.height / 2f),
            thumb = Size(thumbWidth + 10.dp.toPx() * held, restSize + 14.dp.toPx() * held),
            body = track,
            solid = thumb,
            press = press,
        )
    }
}

/** Di antara dua sisi bergerak bebas; melewati ujung terasa seperti menarik karet. */
private fun rubberEdge(position: Float): Float {
    val inside = position.coerceIn(0f, 1f)
    return inside + 0.14f * tanh((position - inside) * 1.6f)
}
