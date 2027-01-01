package com.aether.x.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.aether.x.ui.theme.LocalAetherPalette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

private val TrackRest = 26.dp
private val TrackPressed = 30.dp

/**
 * Slider jalur tebal. Geserannya relatif terhadap posisi awal (nilai tidak melompat saat disentuh),
 * pegangannya membesar menjadi tetes kaca selama ditekan, dan ujungnya meregang seperti karet saat ditarik melewati batas.
 * Geseran vertikal tetap milik halaman.
 */
@Composable
fun AetherSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalHapticEnabled.current

    val start = valueRange.start
    val span = (valueRange.endInclusive - start).coerceAtLeast(0.0001f)
    val fraction = ((value - start) / span).coerceIn(0f, 1f)
    val latestFraction by rememberUpdatedState(fraction)
    val latestFinished by rememberUpdatedState(onValueChangeFinished)

    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var raw by remember { mutableFloatStateOf(0f) }

    val shown by animateFloatAsState(
        if (dragging) raw.coerceIn(0f, 1f) else fraction,
        when {
            reduceMotion -> snap()
            dragging -> spring(1f, 3000f)
            else -> spring(0.68f, Spring.StiffnessMediumLow)
        },
        label = "sliderFraction",
    )
    val press by animateFloatAsState(
        if (pressed || dragging) 1f else 0f,
        if (reduceMotion) snap() else spring(0.5f, Spring.StiffnessMedium),
        label = "sliderPress",
    )
    val pull by animateFloatAsState(
        if (!dragging) 0f else raw - raw.coerceIn(0f, 1f),
        if (reduceMotion) snap() else spring(0.45f, Spring.StiffnessMedium),
        label = "sliderPull",
    )

    val emitted = remember { mutableFloatStateOf(Float.NaN) }
    val emit by rememberUpdatedState { position: Float ->
        val clamped = position.coerceIn(0f, 1f)
        val snapped = if (steps > 0) (clamped * (steps + 1)).roundToInt() / (steps + 1f) else clamped
        if (snapped != emitted.floatValue) {
            val edge = snapped == 0f || snapped == 1f
            if (!emitted.floatValue.isNaN() && (steps > 0 || edge)) {
                haptic.performIfEnabled(hapticEnabled, HapticFeedbackType.TextHandleMove)
            }
            emitted.floatValue = snapped
            onValueChange(start + snapped * span)
        }
    }

    val inset = with(LocalDensity.current) { TrackRest.toPx() }
    val travel = { (widthPx - inset).coerceAtLeast(1f) }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                setProgress { target ->
                    emitted.floatValue = Float.NaN
                    emit((target - start) / span)
                    latestFinished?.invoke()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { position ->
                        emitted.floatValue = latestFraction
                        emit((position.x - inset / 2f) / travel())
                        latestFinished?.invoke()
                    },
                )
            }
            .draggable(
                state = rememberDraggableState { delta ->
                    raw += delta / travel()
                    emit(raw)
                },
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    raw = latestFraction
                    emitted.floatValue = latestFraction
                    dragging = true
                },
                onDragStopped = {
                    dragging = false
                    latestFinished?.invoke()
                },
            )
            .graphicsLayer {
                val stretch = tanh(abs(pull) * 3f) * 0.04f
                scaleX = 1f + stretch
                scaleY = 1f - stretch * 2f
                translationX = tanh(pull * 3f) * 6.dp.toPx()
            },
    ) {
        val track = lerp(TrackRest.toPx(), TrackPressed.toPx(), press)
        val top = (size.height - track) / 2f
        val radius = CornerRadius(track / 2f)
        drawRoundRect(palette.accent.copy(alpha = 0.16f), Offset(0f, top), Size(size.width, track), radius)

        val rest = TrackRest.toPx()
        val grip = rest / 2f + (size.width - rest) * shown.coerceIn(0f, 1f)
        val fill = (grip + rest / 2f).coerceIn(track.coerceAtMost(size.width), size.width)
        drawRoundRect(palette.accent, Offset(0f, top), Size(fill, track), radius)

        if (steps in 1..20) {
            for (index in 0..steps + 1) {
                val x = rest / 2f + (size.width - rest) * index / (steps + 1f)
                // Titik di bawah pegangan disembunyikan supaya tidak menumpuk.
                if (abs(x - grip) < 6.dp.toPx()) continue
                val dot = if (x < grip) palette.onAccent.copy(alpha = 0.45f) else palette.accent.copy(alpha = 0.5f)
                drawCircle(dot, 1.75.dp.toPx(), Offset(x, center.y))
            }
        }

        // Pegangan: garis tipis saat diam, membesar menjadi tetes kaca yang menyatu dengan jalur.
        drawLiquidThumb(
            center = Offset(fill - rest / 2f, center.y),
            thumb = Size(
                lerp(4.dp.toPx(), 52.dp.toPx(), press).coerceAtLeast(1f),
                lerp(track * 0.5f, 42.dp.toPx(), press).coerceAtLeast(1f),
            ),
            body = palette.accent,
            solid = palette.onAccent,
            press = press,
        )
    }
}
