/*
 * Adapted from Kyant0/AndroidLiquidGlass KMP catalog components (Apache-2.0).
 * https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt
 */
package com.aether.x.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.theme.LocalAetherStyle
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.effect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Progress seleksi mengikuti posisi kapsul; dipakai untuk tint ikon/label di fase draw. */
internal val LocalLiquidBottomTabSelectionProgress =
    staticCompositionLocalOf<(Int) -> Float> { { 0f } }

/** Progres tahan 0..1 (boleh sedikit lewat karena kenyal); dibaca di fase layer. */
private val LocalLiquidBottomTabPress = staticCompositionLocalOf<() -> Float> { { 0f } }

// Ukuran konten dibuat sedikit lebih besar daripada ukuran dasar, tetapi tetap proporsional.
private const val NAV_TAB_CONTENT_SCALE = 1.10f

// Pembesaran ikon dan label di dalam kapsul selama ditahan.
private const val HELD_CONTENT_SCALE = 1.14f
private const val CAPSULE_PRESSED_SCALE = 78f / 56f
private const val CAPSULE_MAX_STRETCH = 0.10f

// Pembesaran kapsul per sisi saat ditahan atau digeser; sedikit melewati tepi panel. Nilainya tetap
// (bukan skala) supaya kapsul lebar pada pill dua opsi tidak melebar berlebihan.
private val CAPSULE_SWELL_X = 10.dp
private val CAPSULE_SWELL_Y = 10.dp

// Tonjolan panel di belakang kapsul; tidak boleh lebih besar daripada pembesaran kapsul di atas.
private val BACK_SWELL_X = 7.dp
private val BACK_SWELL_Y = 5.dp

// Lebar leher cairan antara kapsul dan panel, serta ruang gambar di luar bar.
private val MERGE_BLEND = 14.dp
private val MERGE_MARGIN = 24.dp

// Panel ikut tertarik ke arah jari, lalu memantul balik saat dilepas.
private const val PANEL_PULL_DP = 10f
private const val PANEL_LIFT_DP = 7f
private const val PANEL_RETURN_DAMPING = 0.42f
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
 * Liquid Glass bottom tabs. Urutan lapisan: panel cair, ikon, lalu kapsul paling depan.
 * 1. diam: kapsul buram beraksen di dalam panel;
 * 2. ditahan: kapsul menjadi kaca bening ([LIQUID_LENS_SHADER]) yang membesar; ikon dan
 *    label di dalamnya ikut membesar, dan tepi panel melebur halus dengannya ([LIQUID_PANEL_SHADER]);
 * 3. dilepas: isi kembali ke ukuran semula.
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
    // Navbar memakai refraksi optik (lens), bukan blur. Slider blur tidak diterapkan ke panel ini.
    val containerColor = palette.surface.copy(alpha = liquidGlassTintAlpha(glass))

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
        val liftAnimation = remember { Animatable(0f) }
        val light = rememberLiquidLight()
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
                    animationScope.launch {
                        liftAnimation.animateTo(0f, spring(PANEL_RETURN_DAMPING, PANEL_RETURN_STIFFNESS, 0.5f))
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
                    animationScope.launch {
                        liftAnimation.animateTo(0f, spring(PANEL_RETURN_DAMPING, PANEL_RETURN_STIFFNESS, 0.5f))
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
                    animationScope.launch { liftAnimation.snapTo(liftAnimation.value + dragAmount.y) }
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

        // Panel dan kapsul dihitung dalam satu kotak yang lebih besar daripada bar, supaya kapsul
        // yang membesar punya ruang untuk menonjol keluar.
        val frameOf: Density.(Size) -> LiquidMergeFrame = { box ->
            val press = dampedDragAnimation.pressProgress.fastCoerceIn(0f, 1f)
            val stretch = tanh(abs(dampedDragAnimation.velocity) / 8f) * CAPSULE_MAX_STRETCH * press
            val swellX = (dampedDragAnimation.scaleX - 1f) / (CAPSULE_PRESSED_SCALE - 1f)
            val swellY = (dampedDragAnimation.scaleY - 1f) / (CAPSULE_PRESSED_SCALE - 1f)
            val margin = MERGE_MARGIN.toPx()
            val inset = 4.dp.toPx()
            val tab = (box.width - (margin + inset) * 2f).coerceAtLeast(1f) / tabsCount
            val fromStart = margin + inset + (dampedDragAnimation.value + 0.5f) * tab
            LiquidMergeFrame(
                barCenter = Offset(box.width / 2f, box.height / 2f),
                barHalf = Size(
                    box.width / 2f - margin + 2.dp.toPx() * press,
                    box.height / 2f - margin + 1.dp.toPx() * press,
                ),
                pillCenter = Offset(if (isLtr) fromStart else box.width - fromStart, box.height / 2f),
                pillHalf = Size(
                    (tab / 2f + CAPSULE_SWELL_X.toPx() * swellX) * (1f + stretch),
                    (capsuleHeight.toPx() / 2f + CAPSULE_SWELL_Y.toPx() * swellY) * (1f - stretch * 0.5f),
                ),
                backHalf = Size(
                    tab / 2f + BACK_SWELL_X.toPx() * swellX,
                    capsuleHeight.toPx() / 2f + BACK_SWELL_Y.toPx() * swellY,
                ),
                blend = MERGE_BLEND.toPx() * press,
                press = press,
                rimAlpha = if (palette.isDark) 0.38f else 0.60f,
                light = light.value,
                density = 1.dp.toPx(),
            )
        }

        Box(
            Modifier
                .requiredSize(maxWidth + MERGE_MARGIN * 2, barHeight + MERGE_MARGIN * 2)
                .graphicsLayer {
                    translationX = panelOffset
                    val reach = PANEL_LIFT_DP.dp.toPx()
                    translationY = reach * tanh(liftAnimation.value / (reach * 8f))
                }
                .liquidLens(
                    frameOf = frameOf,
                    isPressed = { dampedDragAnimation.pressProgress > 0.001f },
                    lift = if (palette.isDark) 0.05f else 0.03f,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (liquidMergeSupported) {
                MergedGlass(
                    backdrop = backdrop,
                    tint = containerColor,
                    accent = palette.accent,
                    isDark = palette.isDark,
                    capsuleAlpha = capsuleAlpha,
                    frameOf = frameOf,
                )
            } else {
                PlainGlass(
                    backdrop = backdrop,
                    tint = containerColor,
                    accent = palette.accent,
                    isDark = palette.isDark,
                    capsuleAlpha = capsuleAlpha,
                    frameOf = frameOf,
                )
            }

            // Satu baris konten saja: lensa membiaskan ikon ini langsung, tanpa salinan.
            CompositionLocalProvider(
                LocalLiquidBottomTabSelectionProgress provides selectionProgress,
                LocalLiquidBottomTabPress provides { dampedDragAnimation.scaleY.let { (it - 1f) / (CAPSULE_PRESSED_SCALE - 1f) } },
            ) {
                Row(
                    Modifier
                        .requiredSize(this@BoxWithConstraints.maxWidth, barHeight)
                        .padding(4.dp)
                        .then(dampedDragAnimation.modifier),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

/** Kapsul kaca di depan panel dan ikon. Dilepas total saat diam supaya tidak membebani GPU. */
@Composable
private fun Modifier.liquidLens(
    frameOf: Density.(Size) -> LiquidMergeFrame,
    isPressed: () -> Boolean,
    lift: Float,
): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    val shader = remember { RuntimeShader(LIQUID_LENS_SHADER) }
    return graphicsLayer {
        renderEffect = if (isPressed() && size.minDimension > 0f) {
            liquidLensEffect(shader, frameOf(size), lift).asComposeRenderEffect()
        } else {
            null
        }
    }
}

/** Panel cair di belakang kapsul (Android 13+). */
@Composable
private fun BoxScope.MergedGlass(
    backdrop: Backdrop,
    tint: Color,
    accent: Color,
    isDark: Boolean,
    capsuleAlpha: () -> Float,
    frameOf: Density.(Size) -> LiquidMergeFrame,
) {
    Box(
        Modifier
            .matchParentSize()
            .drawPlainBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    // Tanpa blur di sini: panel bening, blur hanya dihitung shader di area kapsul.
                    vibrancy()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val frame = frameOf(size)
                        effect(
                            liquidPanelEffect(
                                shader = obtainRuntimeShader("AetherLiquidPanel", LIQUID_PANEL_SHADER),
                                frame = frame,
                                origin = padding,
                                tint = tint,
                                accent = accent.copy(
                                    alpha = (capsuleAlpha() * (1f - frame.press)).fastCoerceIn(0f, 1f),
                                ),
                                frost = if (isDark) 0.08f else 0.35f,
                                shadowAlpha = if (isDark) 0.22f else 0.10f,
                            ),
                        )
                    }
                },
            ),
    )
}

/** Android 12: tanpa RuntimeShader, panel bening dan kapsul blur, tetapi tanpa pembiasan dan leburan. */
@Composable
private fun BoxScope.PlainGlass(
    backdrop: Backdrop,
    tint: Color,
    accent: Color,
    isDark: Boolean,
    capsuleAlpha: () -> Float,
    frameOf: Density.(Size) -> LiquidMergeFrame,
) {
    Box(
        Modifier
            .matchParentSize()
            .padding(MERGE_MARGIN)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = { vibrancy() },
                onDrawSurface = { drawRect(tint) },
            ),
    )
    // Hanya kapsul yang blur; kotaknya mengikuti posisi kapsul.
    Box(
        Modifier
            .matchParentSize()
            .layout { measurable, constraints ->
                val box = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                val frame = frameOf(box)
                val placeable = measurable.measure(
                    Constraints.fixed(
                        (frame.pillHalf.width * 2f).fastRoundToInt().coerceAtLeast(1),
                        (frame.pillHalf.height * 2f).fastRoundToInt().coerceAtLeast(1),
                    ),
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(
                        (frame.pillCenter.x - frame.pillHalf.width).fastRoundToInt(),
                        (frame.pillCenter.y - frame.pillHalf.height).fastRoundToInt(),
                    )
                }
            }
            .graphicsLayer { alpha = capsuleAlpha().fastCoerceIn(0f, 1f) }
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    blur(14.dp.toPx())
                },
            ),
    )
    Canvas(Modifier.matchParentSize()) {
        val frame = frameOf(size)
        val alpha = maxOf(capsuleAlpha(), frame.press).fastCoerceIn(0f, 1f)
        val topLeft = Offset(
            frame.pillCenter.x - frame.pillHalf.width,
            frame.pillCenter.y - frame.pillHalf.height,
        )
        val pill = Size(frame.pillHalf.width * 2f, frame.pillHalf.height * 2f)
        val radius = CornerRadius(pill.minDimension / 2f)
        drawRoundRect(Color.White.copy(alpha = if (isDark) 0.10f else 0.40f), topLeft, pill, radius, alpha = alpha)
        drawRoundRect(accent.copy(alpha = 0.14f), topLeft, pill, radius, alpha = alpha)
    }
}

/** One selectable tab used inside LiquidBottomTabs. Sentuhan ditangani oleh LiquidBottomTabs. */
@Composable
fun RowScope.LiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .semantics {
                role = Role.Tab
                semanticsOnClick(action = { onClick(); true })
            }
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                scaleX = NAV_TAB_CONTENT_SCALE
                scaleY = NAV_TAB_CONTENT_SCALE
            },
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/**
 * Warna tab berubah ke aksen mengikuti posisi kapsul, dan isinya membesar selama kapsul ditahan
 * di atasnya. Lapisan warnanya dibuat lewat saveLayer supaya ikon tetap tajam saat membesar.
 */
@Composable
fun Modifier.liquidTabTint(index: Int, to: Color): Modifier {
    val progressOf = LocalLiquidBottomTabSelectionProgress.current
    val held = LocalLiquidBottomTabPress.current
    val paint = remember { Paint() }
    return this
        .graphicsLayer {
            val scale = 1f + (HELD_CONTENT_SCALE - 1f) * held() * progressOf(index)
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            val progress = progressOf(index).coerceIn(0f, 1f)
            if (progress <= 0f) {
                drawContent()
                return@drawWithContent
            }
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(Offset.Zero, size), paint)
                drawContent()
                drawRect(to.copy(alpha = to.alpha * progress), blendMode = BlendMode.SrcAtop)
                canvas.restore()
            }
        }
}
