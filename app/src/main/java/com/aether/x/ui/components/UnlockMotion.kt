package com.aether.x.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

private const val ITEM_MILLIS = 680f
private const val STAGGER_MILLIS = 75f
private const val LAST_ORDER = 7
private const val TOTAL_MILLIS = ITEM_MILLIS + STAGGER_MILLIS * LAST_ORDER

/** Cepat di awal lalu mendarat pelan, seperti ikon layar utama iOS setelah kunci dibuka. */
internal val UnlockEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Satu jam untuk semua bagian Dashboard supaya urutan munculnya tetap serempak walau ada frame terlewat. */
@Stable
class UnlockReveal(done: Boolean) {
    private val clock = Animatable(if (done) 1f else 0f)

    val finished: Boolean get() = clock.value >= 1f

    suspend fun play() {
        clock.animateTo(1f, tween(TOTAL_MILLIS.toInt(), easing = LinearEasing))
    }

    fun progress(order: Int): Float {
        val elapsed = clock.value * TOTAL_MILLIS - order.coerceIn(0, LAST_ORDER) * STAGGER_MILLIS
        return UnlockEasing.transform((elapsed / ITEM_MILLIS).coerceIn(0f, 1f))
    }
}

/** Null di luar transisi onboarding. */
val LocalUnlockReveal = staticCompositionLocalOf<UnlockReveal?> { null }

/** Bagian layar melayang masuk dari arah pengguna (besar ke ukuran asli) sesuai [order]. */
@Composable
fun Modifier.unlockItem(order: Int): Modifier {
    val reveal = LocalUnlockReveal.current ?: return this
    // Jam dibaca saat menggambar, jadi tidak ada recompose di tiap frame.
    return graphicsLayer {
        val p = reveal.progress(order)
        val scale = 1.16f - 0.16f * p
        scaleX = scale
        scaleY = scale
        translationY = (1f - p) * 36.dp.toPx()
        alpha = (p * 1.4f).coerceIn(0f, 1f)
    }
}
