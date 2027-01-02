/*
 * Adapted from Kyant0/AndroidLiquidGlass KMP catalog components (Apache-2.0).
 * https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt
 */
package com.aether.x.ui.components

import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.LocalAetherStyle
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

internal val LocalLiquidBottomTabScale = staticCompositionLocalOf { { 1f } }

/** Progress seleksi mengikuti posisi kapsul; dipakai untuk tint ikon/label di fase draw. */
internal val LocalLiquidBottomTabSelectionProgress =
    staticCompositionLocalOf<(Int) -> Float> { { 0f } }

/** true di dalam lensa kapsul yang sedang ditahan; dipakai untuk menampilkan ikon versi terisi. */
internal val LocalLiquidBottomTabInLens = staticCompositionLocalOf { false }

// Tint kaca cukup pekat supaya warna apa pun di belakang bar hanya membayang, tidak mewarnai bar.
private const val BAR_TINT_MIN = 0.70f
private const val BAR_TINT_RANGE = 0.22f
private const val BAR_BLUR_DP = 5f

// Ukuran konten dibuat sedikit lebih besar daripada ukuran dasar, tetapi tetap proporsional.
private const val NAV_TAB_CONTENT_SCALE = 1.10f

// Magnifikasi konten saat kapsul ditekan/ditarik, sama dengan perilaku referensi.
private const val CAPSULE_MAGNIFY = 1.20f
private const val CAPSULE_PRESSED_SCALE = 78f / 56f
private const val CAPSULE_MAX_STRETCH = 0.10f

// Tarikan panel dan spring balik mengikuti karakteristik source Kyant0.
private const val PANEL_PULL_DP = 4f
private const val PANEL_RETURN_DAMPING = 1f
private const val PANEL_RETURN_STIFFNESS = 300f

// Lompatan berantai untuk perpindahan tab jauh agar animasi tidak melesat tiba-tiba.
private const val FAR_DIRECT_MAX_TABS = 16f
private const val FAR_HOP_TABS = 1.2f
private const val FAR_HOP_HANDOFF = 0.6f
private const val FAR_HOP_TIMEOUT_MS = 450L

private class TabDragState {
    var target = 0f
    var travelled = 0f
}

/** Menjaga perpindahan beberapa tab tetap kontinu, tanpa mengubah gesture bawaan kapsul. */
private class CapsuleTravel(private val scope: CoroutineScope) {
    private var job: Job? = null

    var lastTarget: Float = Float.NaN
        private set

    fun takeOver() {
        job?.cancel()
        job = null
        lastTarget = Float.NaN
    }

    fun travel(anim: DampedDragAnimation, target: Float, settle: Boolean) {
        job?.cancel()
        job = null
        lastTarget = target
        val from = anim.value
        if (abs(target - from) <= FAR_DIRECT_MAX_TABS) {
            if (settle) anim.animateToValue(target) else anim.updateValue(target)
            return
        }

        job = scope.launch {
            var position = from
            var guard = 0
            while (abs(target - position) > FAR_HOP_TABS * 1.6f && guard++ < 24) {
                val direction = sign(target - position)
                val segmentStart = position
                anim.updateValue(segmentStart + direction * FAR_HOP_TABS)
                position = withTimeoutOrNull(FAR_HOP_TIMEOUT_MS) {
                    snapshotFlow { anim.value }
                        .first { (it - segmentStart) * direction >= FAR_HOP_TABS * FAR_HOP_HANDOFF }
                } ?: anim.value
            }
            if (settle) anim.animateToValue(target) else anim.updateValue(target)
        }
    }
}

/**
 * Liquid Glass bottom tabs. Struktur visual mengikuti referensi Kyant0:
 * 1. kaca utama bertint netral dengan blur tipis, lens dan highlight interaktif;
 * 2. salinan konten transparan untuk refraksi/lensa kapsul;
 * 3. kapsul pilihan dengan chromatic aberration, highlight, shadow dan inner shadow.
 *
 * Gesture tetap dikelola satu jalur: tekan untuk membawa kapsul ke tab tujuan, seret untuk
 * mengikuti jari, lalu lepaskan untuk settle ke tab terdekat.
 */
@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    barHeight: Dp = 60.dp,
    /** true bila berada di halaman yang bisa di-scroll: geseran vertikal tidak memilih tab. */
    yieldToVerticalScroll: Boolean = false,
    /** 0 = kapsul tersembunyi karena tidak ada tab yang terpilih. */
    capsuleAlpha: () -> Float = { 1f },
    content: @Composable RowScope.() -> Unit,
) {
    if (tabsCount <= 0) return

    val style = LocalAetherStyle.current
    val palette = LocalAetherPalette.current
    val glass = style.glassLevel.coerceIn(0f, 1f)
    val capsuleHeight = (barHeight - 8.dp).coerceAtLeast(1.dp)
    // Slider kaca tetap berpengaruh, tetapi bar tidak pernah sebening latarnya.
    val containerColor = palette.surface.copy(alpha = BAR_TINT_MIN + BAR_TINT_RANGE * glass)
    // Tint yang sama ditaruh di belakang lensa kapsul: saat ditahan, latarnya tidak tampil mentah.
    val tintBackdrop = rememberCanvasBackdrop {
        // Lebih besar dari kapsul karena lensa juga mengambil gambar dari luar tepinya.
        drawRect(
            containerColor,
            topLeft = Offset(-size.width, -size.height),
            size = Size(size.width * 3f, size.height * 3f),
        )
    }

    val tabsBackdrop = rememberLayerBackdrop()
    val selectedTabReaderState = rememberUpdatedState(selectedTabIndex)
    val onTabSelectedState = rememberUpdatedState(onTabSelected)
    val selectedTabReader = remember { { selectedTabReaderState.value() } }

    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8.dp.toPx()).coerceAtLeast(1f) / tabsCount
        }
        val tapSlopPx = with(density) { 8.dp.toPx() }
        val tabWidthState = rememberUpdatedState(tabWidth)
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, constraints.maxWidth) {
            derivedStateOf {
                val width = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val fraction = (offsetAnimation.value / width).fastCoerceIn(-1f, 1f)
                with(density) {
                    PANEL_PULL_DP.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember(selectedTabReader) {
            mutableIntStateOf(selectedTabReader().fastCoerceIn(0, tabsCount - 1))
        }
        val drag = remember { TabDragState() }
        var selectJob by remember { mutableStateOf<Job?>(null) }
        val capsuleTravel = remember(animationScope) { CapsuleTravel(animationScope) }

        val dampedDragAnimation = remember(animationScope, tabsCount, isLtr) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabReader().fastCoerceIn(0, tabsCount - 1).toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = CAPSULE_PRESSED_SCALE,
                yieldToVerticalScroll = yieldToVerticalScroll,
                onDragCancelled = {
                    capsuleTravel.travel(this, currentIndex.toFloat(), settle = true)
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(PANEL_RETURN_DAMPING, PANEL_RETURN_STIFFNESS, 0.5f))
                    }
                },
                onDragStarted = { position ->
                    val width = tabWidthState.value.coerceAtLeast(1f)
                    val column = (position.x / width).toInt().coerceIn(0, tabsCount - 1)
                    val index = if (isLtr) column else tabsCount - 1 - column
                    drag.target = index.toFloat()
                    drag.travelled = 0f
                    capsuleTravel.travel(this, drag.target, settle = false)
                },
                onDragStopped = {
                    val targetIndex = drag.target.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    val isTap = drag.travelled < tapSlopPx
                    val changed = targetIndex != currentIndex
                    currentIndex = targetIndex
                    capsuleTravel.travel(this, targetIndex.toFloat(), settle = true)
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(PANEL_RETURN_DAMPING, PANEL_RETURN_STIFFNESS, 0.5f),
                        )
                    }
                    if (changed || isTap) {
                        selectJob?.cancel()
                        selectJob = animationScope.launch {
                            if (isTap && changed) delay(140)
                            onTabSelectedState.value(targetIndex)
                        }
                    }
                },
                onDrag = { _, dragAmount ->
                    val width = tabWidthState.value.coerceAtLeast(1f)
                    drag.travelled += abs(dragAmount.x)
                    drag.target = (
                        drag.target + dragAmount.x / width * if (isLtr) 1f else -1f
                    ).fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    if (drag.travelled >= tapSlopPx) {
                        capsuleTravel.takeOver()
                        updateValue(drag.target)
                    }
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                },
            )
        }

        LaunchedEffect(selectedTabReader) {
            snapshotFlow { selectedTabReader() }.collectLatest { index ->
                currentIndex = index.fastCoerceIn(0, tabsCount - 1)
            }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }.drop(1).collectLatest { index ->
                if (capsuleTravel.lastTarget != index.toFloat() &&
                    abs(dampedDragAnimation.targetValue - index) > 0.001f
                ) {
                    capsuleTravel.travel(dampedDragAnimation, index.toFloat(), settle = true)
                }
            }
        }

        val selectionProgress: (Int) -> Float = { index ->
            (1f - abs(dampedDragAnimation.value - index.toFloat())).coerceIn(0f, 1f) * capsuleAlpha()
        }
        val baseSelectionProgress: (Int) -> Float = { index ->
            if (dampedDragAnimation.value.fastRoundToInt() == index) capsuleAlpha() else 0f
        }

        // panelOffset hanya boleh dibaca di dalam graphicsLayer: membacanya di sini membuat seluruh
        // navbar recompose di tiap frame selama digeser.

        // 1) Kaca dasar: blur tipis dan lensa. Tanpa vibrancy, yang membuat warna latar makin mencolok.
        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides { 1f },
            LocalLiquidBottomTabSelectionProgress provides baseSelectionProgress,
        ) {
            Row(
                Modifier
                    .graphicsLayer { translationX = panelOffset }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            blur(BAR_BLUR_DP.dp.toPx())
                            lens(20.dp.toPx(), 24.dp.toPx())
                        },
                        highlight = { Highlight.Default.copy(alpha = 0.7f) },
                        layerBlock = {
                            val progress = dampedDragAnimation.pressProgress
                            val scale = lerp(1f, 1f + 16.dp.toPx() / size.width, progress)
                            scaleX = scale
                            scaleY = scale
                        },
                        onDrawSurface = {
                            drawRect(containerColor)
                        },
                    )
                    .height(barHeight)
                    .fillMaxWidth()
                    .padding(4.dp)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }

        // 2) Ribbon: salinan konten transparan yang selalu direfraksikan oleh lens kapsul.
        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, CAPSULE_MAGNIFY, dampedDragAnimation.pressProgress)
            },
            LocalLiquidBottomTabSelectionProgress provides { 1f },
            LocalLiquidBottomTabInLens provides true,
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer {
                        translationX = panelOffset
                        alpha = dampedDragAnimation.pressProgress.fastCoerceIn(0f, 1f)
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            lens(
                                34.dp.toPx(),
                                34.dp.toPx(),
                            )
                        },
                        highlight = {
                            Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress)
                        },
                        onDrawSurface = {
                            drawRect(containerColor)
                        },
                    )
                    .height(capsuleHeight)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }

        // 3) Selected capsule: lens chromatic hanya saat ditekan/drag, plus rim + shadow asli.
        Box(
            Modifier
                .padding(horizontal = 4.dp)
                .graphicsLayer {
                    alpha = maxOf(capsuleAlpha(), dampedDragAnimation.pressProgress).fastCoerceIn(0f, 1f)
                    translationX = if (isLtr) {
                        dampedDragAnimation.value * tabWidth + panelOffset
                    } else {
                        size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                    }
                }
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tintBackdrop, tabsBackdrop),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress.fastCoerceIn(0f, 1f)
                        // Idle: kaca buram, isi di belakang diblur. Ikon & label ada di layer
                        // foreground di atas kapsul, jadi tetap tajam.
                        if (progress < 1f) blur(24.dp.toPx() * (1f - progress))
                        lens(
                            12.dp.toPx() * progress,
                            20.dp.toPx() * progress,
                            chromaticAberration = true,
                        )
                    },
                    highlight = {
                        // Rim tipis tetap terlihat saat idle supaya bentuk kaca buramnya jelas.
                        Highlight.Default.copy(
                            alpha = lerp(0.8f, 1f, dampedDragAnimation.pressProgress.fastCoerceIn(0f, 1f)),
                        )
                    },
                    shadow = {
                        Shadow(alpha = 0f)
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress.fastCoerceIn(0f, 1f)
                        InnerShadow(
                            radius = 8.dp * progress,
                            alpha = progress * 0.25f,
                        )
                    },
                    layerBlock = {
                        // Regangan tipis searah gerak, hanya selama ditekan: saat diam kapsul selalu utuh.
                        val press = dampedDragAnimation.pressProgress.fastCoerceIn(0f, 1f)
                        val stretch = tanh(abs(dampedDragAnimation.velocity) / 8f) * CAPSULE_MAX_STRETCH * press
                        scaleX = dampedDragAnimation.scaleX * (1f + stretch)
                        scaleY = dampedDragAnimation.scaleY * (1f - stretch * 0.5f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress.fastCoerceIn(0f, 1f)
                        val idle = 1f - progress
                        // Lapisan netral penanda tab aktif; memudar saat ditekan agar lensa bening.
                        drawRect(palette.textPrimary.copy(alpha = if (palette.isDark) 0.12f else 0.09f), alpha = idle)
                    },
                )
                .height(capsuleHeight)
                .fillMaxWidth(1f / tabsCount),
        )

        // Foreground tetap tajam saat idle. Saat ditahan ia memudar agar isi ribbon terlihat
        // melalui lensa, tetapi tetap menjadi area gesture utama.
        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides { 1f },
            LocalLiquidBottomTabSelectionProgress provides selectionProgress,
        ) {
            Row(
                Modifier
                    .graphicsLayer {
                        translationX = panelOffset
                        alpha = 1f - dampedDragAnimation.pressProgress.fastCoerceIn(0f, 1f)
                    }
                    .height(barHeight)
                    .fillMaxWidth()
                    .padding(4.dp)
                    .then(dampedDragAnimation.modifier),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/** One selectable tab used inside LiquidBottomTabs. Sentuhan ditangani oleh LiquidBottomTabs. */
@Composable
fun RowScope.LiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scale = LocalLiquidBottomTabScale.current
    Column(
        modifier
            .semantics {
                role = Role.Tab
                semanticsOnClick(action = { onClick(); true })
            }
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val targetScale = scale() * NAV_TAB_CONTENT_SCALE
                scaleX = targetScale
                scaleY = targetScale
            },
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** Crossfade warna dasar tab ke warna aksen mengikuti posisi kapsul pada fase draw. */
@Composable
fun Modifier.liquidTabTint(index: Int, to: Color): Modifier {
    val progressOf = LocalLiquidBottomTabSelectionProgress.current
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val progress = progressOf(index).coerceIn(0f, 1f)
            if (progress > 0f) {
                drawRect(to.copy(alpha = to.alpha * progress), blendMode = BlendMode.SrcAtop)
            }
        }
}
