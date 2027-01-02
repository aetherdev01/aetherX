package com.aether.x.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay

private const val ITEM_MILLIS = 680f
private const val STAGGER_MILLIS = 75f
private const val LAST_ORDER = 7
private const val TOTAL_MILLIS = ITEM_MILLIS + STAGGER_MILLIS * LAST_ORDER

/** Cepat di awal lalu mendarat pelan, seperti ikon layar utama iOS setelah kunci dibuka. */
internal val UnlockEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Terangkat seolah didorong jari, lalu melambat. */
private val LiftEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** Satu jam untuk semua bagian Dashboard supaya urutan munculnya tetap serempak walau ada frame terlewat. */
@Stable
class UnlockReveal(done: Boolean) {
    private val clock = Animatable(if (done) 1f else 0f)

    val finished: Boolean get() = clock.value >= 1f

    suspend fun play() {
        clock.animateTo(1f, tween(TOTAL_MILLIS.toInt(), easing = LinearEasing))
    }

    suspend fun finish() {
        clock.snapTo(1f)
    }

    fun progress(order: Int): Float {
        val elapsed = clock.value * TOTAL_MILLIS - order.coerceIn(0, LAST_ORDER) * STAGGER_MILLIS
        return UnlockEasing.transform((elapsed / ITEM_MILLIS).coerceIn(0f, 1f))
    }
}

/** Null di luar transisi buka kunci. */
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

/**
 * Membuka [dashboard] seperti layar kunci: [cover] terangkat ke atas dan memudar, lalu header, kartu,
 * dan navbar muncul bertahap. Dipakai layar pembuka dan akhir onboarding.
 *
 * [unlocked] sebaiknya disimpan dengan rememberSaveable: bila sudah true sejak awal (layar diputar,
 * kembali dari halaman lain), Dashboard langsung tampil tanpa animasi.
 */
@Composable
fun UnlockTransition(
    unlocked: Boolean,
    dashboard: @Composable () -> Unit,
    cover: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotionEnabled.current
    val reveal = remember { UnlockReveal(done = unlocked) }
    var coverVisible by remember { mutableStateOf(!unlocked) }

    LaunchedEffect(unlocked) {
        if (!unlocked || !coverVisible) return@LaunchedEffect
        // Dashboard disusun dulu di balik layer; kerja beratnya selesai sebelum animasi mulai.
        repeat(3) { withFrameNanos { } }
        delay(100)
        coverVisible = false
        if (reduceMotion) {
            // Tetap ditandai selesai, supaya isi tidak hilang bila "Kurangi animasi" dimatikan nanti.
            reveal.finish()
        } else {
            delay(90)
            reveal.play()
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (unlocked) {
            CompositionLocalProvider(LocalUnlockReveal provides if (reduceMotion) null else reveal) {
                Box(Modifier.fillMaxSize()) { dashboard() }
            }
        }
        AnimatedVisibility(
            visible = coverVisible,
            enter = EnterTransition.None,
            exit = if (reduceMotion) ExitTransition.None
            else slideOutVertically(tween(640, easing = LiftEasing)) { -it } + fadeOut(tween(300, delayMillis = 120)),
        ) {
            Box(Modifier.fillMaxSize().background(LocalAetherPalette.current.bg)) { cover() }
        }
    }
}
