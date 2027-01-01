package com.aether.x.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Ditahan selama ini tanpa bergeser: geseran berikutnya menarik tombol, bukan menggulir halaman. */
private const val HOLD_TO_PULL_MS = 180L

/** Posisi jari dan tarikan kenyal satu tombol. Semua nilainya dibaca di fase layer/draw. */
private class JellyState(private val scope: CoroutineScope) {
    val press = Animatable(0f)
    private val pull = Animatable(Offset.Zero, Offset.VectorConverter)
    private var origin = Offset.Zero
    private var pulledTo = Offset.Zero

    val offset: Offset get() = pull.value
    val finger: Offset get() = origin + pull.value

    fun down(position: Offset) {
        origin = position
        pulledTo = Offset.Zero
        scope.launch { press.animateTo(1f, spring(0.55f, 500f)) }
    }

    fun move(position: Offset) {
        // Jari yang diam tetap mengirim event; pegas tidak perlu dimulai ulang untuk itu.
        val target = position - origin
        if ((target - pulledTo).getDistance() < 0.5f) return
        pulledTo = target
        scope.launch { pull.animateTo(target, spring(0.6f, 900f)) }
    }

    fun up() {
        scope.launch { press.animateTo(0f, spring(0.45f, Spring.StiffnessMediumLow)) }
        scope.launch { pull.animateTo(Offset.Zero, spring(0.36f, 380f)) }
    }
}

/**
 * Tombol kenyal ala iOS: selama ditahan, tombol ikut tertarik ke arah jari, memanjang searah tarikan
 * dan menipis di arah lain, lalu memantul balik saat dilepas. Tidak mengambil ketukan, dan menyerah
 * begitu halaman mulai menggulir.
 *
 * @param pressScale skala dasar; menerima progres tekan 0..1.
 * @param glow cahaya mengikuti jari, hanya mengenai piksel tombolnya.
 */
@Composable
internal fun Modifier.jelly(glow: Boolean = false, pressScale: (press: Float) -> Float): Modifier {
    if (LocalReduceMotionEnabled.current) return this
    val scope = rememberCoroutineScope()
    val state = remember(scope) { JellyState(scope) }
    // pointerInput berada di luar layer: koordinat jari tidak ikut bergeser bersama tombolnya.
    val motion = pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            state.down(down.position)
            var owned = false
            var decided = false
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    // Ketukan pertama memang dikonsumsi clickable di dalamnya; yang dihitung hanya gerakan.
                    if (!change.pressed || (change.previousPressed && change.isConsumed)) break
                    if (!decided && (change.position - down.position).getDistance() > viewConfiguration.touchSlop * 0.8f) {
                        decided = true
                        owned = change.uptimeMillis - down.uptimeMillis >= HOLD_TO_PULL_MS
                    }
                    if (owned) {
                        change.consume()
                    } else if (awaitPointerEvent(PointerEventPass.Final).changes.any {
                            it.id == down.id && it.previousPressed && it.isConsumed
                        }) {
                        break // Halaman mengambil alih untuk menggulir.
                    }
                    state.move(change.position)
                }
            } finally {
                state.up()
            }
        }
    }.graphicsLayer {
        val pull = state.offset
        val base = pressScale(state.press.value)
        val reach = (if (size.width > 240.dp.toPx()) 9.dp else 14.dp).toPx()
        val x = tanh(pull.x / (reach * 5f))
        val y = tanh(pull.y / (reach * 5f))
        translationX = reach * x
        translationY = reach * y
        scaleX = base * (1f + stretch(abs(x), abs(y), size.width))
        scaleY = base * (1f + stretch(abs(y), abs(x), size.height))
        if (glow && state.press.value > 0.001f) compositingStrategy = CompositingStrategy.Offscreen
    }
    if (!glow) return motion
    return motion.drawWithContent {
        drawContent()
        val p = state.press.value.coerceIn(0f, 1f)
        if (p > 0.001f) {
            val center = Offset(state.finger.x.coerceIn(0f, size.width), state.finger.y.coerceIn(0f, size.height))
            drawRect(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.26f * p), Color.Transparent),
                    center = center,
                    radius = (size.minDimension * 1.8f).coerceAtLeast(1f),
                ),
                blendMode = BlendMode.SrcAtop,
            )
        }
    }
}

/** Memanjang searah tarikan, menipis di arah lain; dibatasi supaya tombol kecil tidak penyok. */
private fun Density.stretch(along: Float, across: Float, length: Float): Float {
    val px = length.coerceAtLeast(1f)
    return (10.dp.toPx() * along / px).coerceAtMost(0.16f) - (5.dp.toPx() * across / px).coerceAtMost(0.09f)
}
