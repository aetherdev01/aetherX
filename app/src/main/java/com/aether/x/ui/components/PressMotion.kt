package com.aether.x.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Efek sentuh bawaan seluruh aplikasi: isi mengecil lalu memantul kembali, dengan sorotan membulat.
 * Ketukan sangat singkat pun memainkan gerakannya sampai selesai.
 */
data class PressIndication(private val highlight: Color, private val animateScale: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressNode(interactionSource, highlight, animateScale)
}

private class PressNode(
    private val source: InteractionSource,
    private val highlight: Color,
    private val animateScale: Boolean,
) : Modifier.Node(), DrawModifierNode {
    private val progress = Animatable(0f)
    private var focused = false

    override fun onAttach() {
        coroutineScope.launch {
            var motion: Job? = null
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        motion?.cancel()
                        motion = launch { progress.animateTo(1f, tween(90)) }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        val pressing = motion
                        motion = launch {
                            pressing?.join()
                            progress.animateTo(0f, spring(0.45f, Spring.StiffnessMediumLow))
                        }
                    }
                    is FocusInteraction.Focus -> { focused = true; invalidateDraw() }
                    is FocusInteraction.Unfocus -> { focused = false; invalidateDraw() }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val p = progress.value
        if (animateScale && p != 0f) {
            scale(1f - 0.03f * p) { this@draw.drawContent() }
        } else {
            drawContent()
        }
        val alpha = 0.09f * p.coerceIn(0f, 1f) + if (focused) 0.08f else 0f
        if (alpha > 0f) {
            drawRoundRect(
                highlight.copy(alpha = alpha),
                cornerRadius = CornerRadius(minOf(18.dp.toPx(), size.minDimension / 2f)),
            )
        }
    }
}

/** Pantulan tekan untuk tombol Material yang tidak memakai indikasi aplikasi. */
@Composable
fun Modifier.pressBounce(pressedScale: Float = 0.95f): Modifier {
    if (LocalReduceMotionEnabled.current) return this
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(0.45f, Spring.StiffnessMediumLow),
        label = "pressBounce",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            pressed = true
            try {
                waitForUpOrCancellation(PointerEventPass.Initial)
            } finally {
                pressed = false
            }
        }
    }
}

/** Gelombang warna aksen dari sisi kanan (letak sakelar) setiap kali [active] berubah menjadi true. */
@Composable
fun Modifier.activationWave(active: Boolean): Modifier {
    if (LocalReduceMotionEnabled.current) return this
    val accent = LocalAetherPalette.current.accent
    val wave = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(active) }
    LaunchedEffect(active) {
        if (active && !previous) {
            previous = true
            wave.snapTo(0f)
            wave.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
        } else {
            previous = active
            wave.snapTo(1f)
        }
    }
    return drawBehind {
        val p = wave.value
        if (p < 1f) {
            drawCircle(
                accent.copy(alpha = 0.26f * (1f - p)),
                radius = size.width * 1.1f * p,
                center = Offset(size.width - 42.dp.toPx(), size.height / 2f),
            )
        }
    }
}
