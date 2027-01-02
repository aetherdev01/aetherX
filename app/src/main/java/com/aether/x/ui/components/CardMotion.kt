package com.aether.x.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Ambang bawaan 0.01 membuat kartu selebar layar melompat beberapa piksel di akhir pegas. */
private const val SCALE_THRESHOLD = 0.0005f

/** Card muncul bertahap (fade + naik + membesar). Diputar sekali, mati saat "Kurangi animasi". */
@Composable
fun Modifier.cardEnterAnimation(
    index: Int,
    baseDelayMillis: Int = 0,
    durationMillis: Int = 0,
): Modifier {
    if (LocalReduceMotionEnabled.current) return this
    var shown by rememberSaveable { mutableStateOf(false) }
    // Saat Dashboard baru dibuka dari onboarding, kartu ikut gerakan buka kunci, bukan animasi biasa.
    val reveal = LocalUnlockReveal.current
    val unlocking = remember { reveal != null && !reveal.finished && !shown }
    if (unlocking) {
        LaunchedEffect(Unit) { shown = true }
        return unlockItem(index + 1)
    }
    val progress = remember { Animatable(if (shown) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (shown) {
            progress.snapTo(1f)
        } else {
            delay(baseDelayMillis + index.coerceIn(0, 6) * 40L)
            // Ditandai sejak mulai: kartu yang keluar layar di tengah animasi tidak mengulang dari awal.
            shown = true
            progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 28.dp.toPx()
        scaleX = 0.95f + 0.05f * p
        scaleY = 0.95f + 0.05f * p
    }
}

@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    if (LocalReduceMotionEnabled.current) return this
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        visibilityThreshold = SCALE_THRESHOLD,
        label = "pressScale",
    )
    // Dibaca saat menggambar: kartu tidak recompose di tiap frame.
    return jelly { scale }
}

@Composable
fun rememberPressScaleInteractionSource(): MutableInteractionSource = remember { MutableInteractionSource() }

/**
 * Efek "pegas" saat card ditahan (long-press) untuk drag-reorder di
 * Dashboard: begitu [isDragging] jadi true, card menyembul (scale up +
 * sedikit terangkat) dengan pegas yang agak "hidup" (medium bounce), lalu
 * saat dilepas kembali ke ukuran normal dengan pegas yang lebih tenang
 * (no bounce) supaya tidak terasa mantul-mantul berlebihan saat mendarat
 * di posisi barunya.
 */
@Composable
fun Modifier.dragPopEffect(isDragging: Boolean): Modifier {
    if (LocalReduceMotionEnabled.current) return this
    val popScale by animateFloatAsState(
        targetValue = if (isDragging) 1.035f else 1f,
        animationSpec = spring(
            dampingRatio = if (isDragging) Spring.DampingRatioLowBouncy else Spring.DampingRatioMediumBouncy,
            stiffness = if (isDragging) Spring.StiffnessMediumLow else Spring.StiffnessMedium,
        ),
        visibilityThreshold = SCALE_THRESHOLD,
        label = "dragPopScale",
    )
    val lift by animateFloatAsState(
        targetValue = if (isDragging) -4f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "dragPopLift",
    )
    val tilt by animateFloatAsState(
        targetValue = if (isDragging) -0.35f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "dragPopTilt",
    )
    return this.graphicsLayer {
        scaleX = popScale
        scaleY = popScale
        translationY = lift
        rotationZ = tilt
    }
}
