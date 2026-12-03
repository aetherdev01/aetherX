package com.aether.x.ui.components

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.LocalAetherStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** Haze source khusus kartu statis dan panel. */
val LocalCardHaze = staticCompositionLocalOf<HazeState?> { null }

/** Haze source untuk navbar, drawer, dan panel overlay. */
val LocalBackdropHaze = staticCompositionLocalOf<HazeState?> { null }

/** Haze state tingkat Activity, tetap tersedia untuk pemanggil lama. */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Opacity helper lama dipertahankan agar file lama yang belum disentuh tetap kompatibel. */
fun liquidGlassTintAlpha(level: Float): Float = 0.04f + 0.80f * level.coerceIn(0f, 1f)

fun blurRadiusFor(blur: Float): Float = 5f + 20f * blur.coerceIn(0f, 1f)
fun cardBlurRadiusFor(blur: Float): Float = 4f + 16f * blur.coerceIn(0f, 1f)

/**
 * Surface kartu ringan: tidak mengambil snapshot backdrop, tidak memakai lens,
 * chromatic aberration, atau blur per kartu. Hanya warna permukaan + garis tepi tipis.
 */
@Composable
fun Modifier.aetherCardSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    accent: Color = LocalAetherPalette.current.accent,
): Modifier {
    val palette = LocalAetherPalette.current
    return this
        .clip(shape)
        .background(palette.surface.copy(alpha = if (palette.isDark) 0.92f else 0.96f))
        .drawWithContent {
            drawContent()
            val lineInset = 16.dp.toPx()
            if (size.width > lineInset * 2f) {
                drawLine(
                    color = accent.copy(alpha = if (palette.isDark) 0.11f else 0.08f),
                    start = Offset(lineInset, 0.75.dp.toPx()),
                    end = Offset(size.width - lineInset, 0.75.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
        }
        .border(1.dp, palette.stroke.copy(alpha = 0.72f), shape)
}

/**
 * Blur panel biasa, tanpa Liquid Glass optics. Hanya dipakai untuk panel overlay
 * (drawer/dialog/dropdown), bukan setiap item di dalam LazyColumn.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun Modifier.glassPanel(
    shape: Shape,
    minAlpha: Float = 0.04f,
    hazeState: HazeState? = LocalBackdropHaze.current ?: LocalCardHaze.current ?: LocalHazeState.current,
    blurBoost: Float = 1f,
    tintScale: Float = 1f,
    tintAfterBlur: Boolean = true,
): Modifier {
    val palette = LocalAetherPalette.current
    val blur = LocalAetherStyle.current.blur.coerceIn(0f, 1f)
    val separateWindow = LocalView.current.parent is DialogWindowProvider
    val radius = ((6f + 10f * blur) * blurBoost.coerceIn(0.5f, 1.5f)).coerceIn(5f, 20f)
    val fillAlpha = ((0.72f + (1f - blur) * 0.14f) * tintScale.coerceIn(0.75f, 1.2f))
        .coerceIn(0.68f, 0.94f)
        .coerceAtLeast(minAlpha.coerceIn(0f, 0.94f))

    var result = this.clip(shape)
    // Haze cannot sample another Android window. Dialogs use FLAG_BLUR_BEHIND below.
    if (!separateWindow && hazeState != null && blur > 0.01f) {
        result = result.hazeEffect(state = hazeState) {
            blurRadius = radius.dp
            noiseFactor = 0f
        }
    }
    return result
        .background(palette.surface.copy(alpha = fillAlpha), shape)
        .border(1.dp, palette.stroke.copy(alpha = 0.76f), shape)
}

/** Latar statis. Dua HazeState dipisah agar sumber konten tidak merekam efeknya sendiri. */
@Composable
fun AetherBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalAetherPalette.current
    val cardHaze = rememberHazeState(blurEnabled = true)
    val backdropHaze = rememberHazeState(blurEnabled = true)

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(cardHaze)
                .hazeSource(backdropHaze, zIndex = 0f)
                .background(palette.bg)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = androidx.compose.ui.graphics.Brush.radialGradient(
                            colors = listOf(palette.accent.copy(alpha = 0.055f), Color.Transparent),
                            center = Offset(size.width * 0.08f, size.height * 0.06f),
                            radius = maxOf(size.width, size.height) * 0.68f,
                        ),
                    )
                },
        )
        CompositionLocalProvider(
            LocalCardHaze provides cardHaze,
            LocalBackdropHaze provides backdropHaze,
            content = { Box(Modifier.fillMaxSize(), content = content) },
        )
    }
}

/** Blur latar pada Dialog native menggunakan kemampuan window Android. */
@Composable
fun DialogWindowDim() {
    val blur = LocalAetherStyle.current.blur
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        if (window == null) return@SideEffect
        window.setDimAmount(0.30f - 0.08f * blur)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.attributes = window.attributes.apply {
                blurBehindRadius = (16f + 24f * blur).toInt().coerceIn(16, 40)
            }
        }
    }
}
