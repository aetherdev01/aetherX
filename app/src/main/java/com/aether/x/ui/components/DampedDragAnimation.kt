/*
 * Adapted from Kyant0/AndroidLiquidGlass catalog components (Apache-2.0).
 * https://github.com/Kyant0/AndroidLiquidGlass
 */
package com.aether.x.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private const val RELEASE_TIMEOUT_MS = 700L

class DampedDragAnimation(
    private val animationScope: CoroutineScope,
    val initialValue: Float,
    val valueRange: ClosedFloatingPointRange<Float>,
    val visibilityThreshold: Float,
    val initialScale: Float,
    val pressedScale: Float,
    val onDragStarted: DampedDragAnimation.(position: Offset) -> Unit,
    val onDragStopped: DampedDragAnimation.() -> Unit,
    val onDrag: DampedDragAnimation.(size: IntSize, dragAmount: Offset) -> Unit,
    /** true: geseran vertikal diserahkan ke scroll halaman, pilihan tidak berubah. */
    private val yieldToVerticalScroll: Boolean = false,
    private val onDragCancelled: DampedDragAnimation.() -> Unit = {},
) {
    private var yielded = false

    /** Jari masih menempel; pelepasan dari animasi lain tidak boleh mengempiskan kapsul. */
    private var held = false

    /** Naik tiap tekanan baru, supaya pelepasan lama yang masih menunggu tidak memotongnya. */
    private var pressId = 0
    private var locked = true
    private var travelX = 0f
    private var travelY = 0f

    // Spring posisi, velocity, dan skala mengikuti tuning referensi Kyant0.
    private val valueAnimationSpec = spring(1f, 600f, visibilityThreshold)
    private val velocityAnimationSpec = spring(0.5f, 300f, visibilityThreshold * 10f)
    private val pressProgressAnimationSpec = spring(1f, 1000f, 0.001f)
    private val scaleXAnimationSpec = spring(0.6f, 250f, 0.001f)
    private val scaleYAnimationSpec = spring(0.7f, 250f, 0.001f)

    private val valueAnimation = Animatable(initialValue, visibilityThreshold)
    private val velocityAnimation = Animatable(0f, 5f)
    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val scaleXAnimation = Animatable(initialScale, 0.001f)
    private val scaleYAnimation = Animatable(initialScale, 0.001f)
    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()

    val value: Float get() = valueAnimation.value
    val progress: Float
        get() {
            val span = valueRange.endInclusive - valueRange.start
            return if (span == 0f) 0f else ((value - valueRange.start) / span).coerceIn(0f, 1f)
        }
    val targetValue: Float get() = valueAnimation.targetValue
    val pressProgress: Float get() = pressProgressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = velocityAnimation.value

    val modifier: Modifier = Modifier.pointerInput(Unit) {
        try {
            trackDrag()
        } finally {
            // Gesture terputus (layar berganti, rotasi): kapsul tetap harus kembali ke bentuk semula.
            if (held) letGo()
        }
    }

    private suspend fun PointerInputScope.trackDrag() {
        inspectDragGestures(
            onDragStart = { down ->
                yielded = false
                held = true
                locked = !yieldToVerticalScroll
                travelX = 0f
                travelY = 0f
                onDragStarted(down.position)
                press()
            },
            onDragEnd = {
                if (!yielded) {
                    onDragStopped()
                    letGo()
                }
            },
            onDragCancel = {
                if (!yielded) {
                    if (yieldToVerticalScroll) onDragCancelled() else onDragStopped()
                    letGo()
                }
            },
        ) { change, dragAmount ->
            if (yielded) return@inspectDragGestures
            if (!locked) {
                // Tentukan arah geseran dulu sebelum mengambil alih dari scroll halaman.
                travelX += abs(dragAmount.x)
                travelY += abs(dragAmount.y)
                val slop = viewConfiguration.touchSlop
                if (travelY > slop && travelY > travelX) {
                    yielded = true
                    onDragCancelled()
                    letGo()
                    return@inspectDragGestures
                }
                if (travelX <= slop) return@inspectDragGestures
                locked = true
            }
            onDrag(size, dragAmount)
            if (dragAmount != Offset.Zero) change.consume()
        }
    }

    private fun letGo() {
        held = false
        release()
    }

    fun press() {
        pressId++
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScale, scaleYAnimationSpec) }
        }
    }

    fun release() {
        val id = pressId
        animationScope.launch {
            awaitFrame()
            if (value != targetValue) {
                val threshold = (valueRange.endInclusive - valueRange.start) * 0.025f
                withTimeoutOrNull(RELEASE_TIMEOUT_MS) {
                    snapshotFlow { valueAnimation.value }
                        .first { abs(it - valueAnimation.targetValue) < threshold }
                }
            }
            if (held || id != pressId) return@launch
            launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
            launch { velocityAnimation.animateTo(0f, velocityAnimationSpec) }
            launch { scaleXAnimation.animateTo(initialScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(initialScale, scaleYAnimationSpec) }
        }
    }

    fun updateValue(value: Float) {
        val target = value.coerceIn(valueRange)
        animationScope.launch {
            valueAnimation.animateTo(target, valueAnimationSpec) { updateVelocity() }
            // Sudah diam. Tanpa ini kecepatan terakhir tertinggal dan kapsul tetap gepeng.
            velocityAnimation.animateTo(0f, velocityAnimationSpec)
        }
    }

    fun animateToValue(value: Float) {
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                val target = value.coerceIn(valueRange)
                launch { valueAnimation.animateTo(target, valueAnimationSpec) }
                if (velocity != 0f) launch { velocityAnimation.animateTo(0f, velocityAnimationSpec) }
                release()
            }
        }
    }

    private fun updateVelocity() {
        val span = valueRange.endInclusive - valueRange.start
        if (span == 0f) return
        velocityTracker.addPosition(SystemClock.uptimeMillis(), Offset(value, 0f))
        val targetVelocity = velocityTracker.calculateVelocity().x / span
        animationScope.launch { velocityAnimation.animateTo(targetVelocity, velocityAnimationSpec) }
    }
}
