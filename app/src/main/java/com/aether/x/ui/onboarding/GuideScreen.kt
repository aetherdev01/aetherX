package com.aether.x.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.ui.components.AetherBackground
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.PageEdge
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.AetherPalette
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.sin
import kotlin.random.Random

private const val SCENE_MILLIS = 4_200

/** Ukuran kanvas adegan dalam satuan gambar; diskalakan ke tinggi yang tersedia. */
private const val PHONE_WIDTH = 190f
private const val PHONE_HEIGHT = 250f

private enum class GuideStep(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    /** Titik waktu yang ditampilkan sebagai gambar diam saat "Kurangi animasi" aktif. */
    val stillAt: Float,
    val scene: DrawScope.(t: Float, p: AetherPalette) -> Unit,
) {
    DASHBOARD(R.string.guide_dashboard_title, R.string.guide_dashboard_body, 0.6f, { t, p -> dashboardScene(t, p) }),
    TWEAK(R.string.guide_tweak_title, R.string.guide_tweak_body, 0.6f, { t, p -> tweakScene(t, p) }),
    GAME(R.string.guide_game_title, R.string.guide_game_body, 0.7f, { t, p -> gameScene(t, p) }),
    MENU(R.string.guide_menu_title, R.string.guide_menu_body, 0.6f, { t, p -> menuScene(t, p) }),
    RESET(R.string.guide_reset_title, R.string.guide_reset_body, 0.3f, { t, p -> resetScene(t, p) }),
}

/**
 * Panduan fitur dengan adegan bergerak. [newInstall] true menambahkan halaman ucapan selamat dan
 * pemberitahuan di akhir; "Lewati" melompat ke halaman itu supaya pemberitahuannya tetap terbaca.
 */
@Composable
fun GuideScreen(newInstall: Boolean, onFinish: () -> Unit) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val scope = rememberCoroutineScope()
    val steps = GuideStep.entries
    val pageCount = steps.size + if (newInstall) 1 else 0
    val lastPage = pageCount - 1
    val pager = rememberPagerState { pageCount }
    val goTo: (Int) -> Unit = { page ->
        scope.launch {
            if (reduceMotion) pager.scrollToPage(page) else pager.animateScrollToPage(page, animationSpec = spring(0.85f, 260f))
        }
    }

    BackHandler(enabled = pager.currentPage > 0 || !newInstall) {
        if (pager.currentPage > 0) goTo(pager.currentPage - 1) else onFinish()
    }

    // pointerInput kosong menahan sentuhan supaya tidak tembus ke layar di belakang panduan.
    AetherBackground(Modifier.fillMaxSize().background(palette.bg).pointerInput(Unit) {}) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterEnd) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = pager.targetPage < lastPage,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(120)),
                ) {
                    TextButton(onClick = { if (newInstall) goTo(lastPage) else onFinish() }) {
                        Text(str(R.string.guide_skip), style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                    }
                }
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                val step = steps.getOrNull(page)
                if (step != null) GuidePage(pager, page, step) else WelcomePage(active = pager.settledPage == page)
            }
            StepIndicator(pager)
            SetupButton(
                label = when {
                    pager.targetPage < lastPage -> R.string.setup_next
                    newInstall -> R.string.guide_start_app
                    else -> R.string.guide_done
                },
                onClick = { if (pager.currentPage >= lastPage) onFinish() else goTo(pager.currentPage + 1) },
            )
        }
    }
}

@Composable
private fun GuidePage(pager: PagerState, page: Int, step: GuideStep) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val offset = { if (reduceMotion) 0f else pager.getOffsetDistanceInPages(page).coerceIn(-1f, 1f) }
    val time = sceneTime()
    val phoneClip = remember {
        Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, PHONE_WIDTH, PHONE_HEIGHT), CornerRadius(24f))) }
    }

    GuideColumn {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(270.dp)
                .graphicsLayer {
                    val o = offset()
                    val scale = 1f - 0.25f * o.absoluteValue
                    scaleX = scale
                    scaleY = scale
                    rotationZ = o * 8f
                    alpha = 1f - o.absoluteValue
                },
        ) {
            // Waktu hanya dibaca di sini: tiap frame menggambar ulang tanpa recompose.
            val t = time?.value ?: step.stillAt
            val unit = size.height / (PHONE_HEIGHT + 20f)
            val float = if (reduceMotion) 0f else sin(t * 2f * PI.toFloat()) * 4f
            drawCircle(palette.accentContainer, radius = size.height * 0.44f, alpha = 0.55f)
            withTransform({
                translate((size.width - PHONE_WIDTH * unit) / 2f, (10f + float) * unit)
                scale(unit, unit, Offset.Zero)
            }) {
                clipPath(phoneClip) {
                    drawRect(palette.bg, size = Size(PHONE_WIDTH, PHONE_HEIGHT))
                    step.scene(this, t, palette)
                }
                drawRoundRect(
                    palette.stroke,
                    size = Size(PHONE_WIDTH, PHONE_HEIGHT),
                    cornerRadius = CornerRadius(24f),
                    style = Stroke(3f),
                )
            }
        }
        GuideText(step.title, step.body, Modifier.graphicsLayer { alpha = 1f - offset().absoluteValue })
    }
}

/** Waktu adegan 0..1 yang berulang, atau null saat "Kurangi animasi" aktif. */
@Composable
private fun sceneTime(): State<Float>? {
    if (LocalReduceMotionEnabled.current) return null
    return rememberInfiniteTransition(label = "guideScene").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SCENE_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "guideSceneTime",
    )
}

@Composable
private fun GuideColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = PageEdge, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun GuideText(@StringRes title: Int, @StringRes body: Int, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            str(title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            str(body),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ── Ucapan selamat dan pemberitahuan untuk instalasi baru ───────────────────

private class Confetti(val x: Float, val delay: Float, val drift: Float, val spin: Float, val size: Float, val color: Int)

@Composable
private fun WelcomePage(active: Boolean) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val status by PrivilegeManager.status.collectAsStateWithLifecycle()
    // Dirayakan sekali saja, tidak diulang saat layar diputar atau halaman digeser balik.
    var celebrated by rememberSaveable { mutableStateOf(false) }
    val pop = remember { Animatable(if (celebrated || reduceMotion) 1f else 0f) }
    val fall = remember { Animatable(if (celebrated || reduceMotion) 1f else 0f) }
    LaunchedEffect(active) {
        if (!active || reduceMotion || (celebrated && pop.value == 1f)) return@LaunchedEffect
        celebrated = true
        launch { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 220f)) }
        fall.animateTo(1f, tween(3_400, easing = LinearEasing))
    }
    val confetti = remember {
        val random = Random(7)
        List(70) {
            Confetti(
                x = random.nextFloat(),
                delay = random.nextFloat() * 0.35f,
                drift = random.nextFloat() * 2f - 1f,
                spin = 360f + random.nextFloat() * 900f,
                size = 6f + random.nextFloat() * 6f,
                color = it % 4,
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        GuideColumn {
            Image(
                painterResource(R.drawable.logo),
                contentDescription = null,
                colorFilter = ColorFilter.tint(palette.accent),
                modifier = Modifier.size(120.dp).graphicsLayer {
                    val v = pop.value
                    scaleX = 0.4f + 0.6f * v
                    scaleY = 0.4f + 0.6f * v
                    rotationZ = (1f - v) * -30f
                    alpha = v.coerceIn(0f, 1f)
                },
            )
            GuideText(R.string.guide_welcome_title, R.string.guide_welcome_body)
            Group(enterIndex = 1) {
                if (status.rootGranted) {
                    NoticeItem(RemixIcons.CheckCircle, palette.success, R.string.guide_notice_root_on, R.string.guide_notice_root_on_desc)
                } else {
                    NoticeItem(RemixIcons.Shield, palette.warning, R.string.guide_notice_root_off, R.string.guide_notice_root_off_desc)
                }
                NoticeItem(RemixIcons.WarningAmber, palette.warning, R.string.guide_notice_care, R.string.guide_notice_care_desc)
                NoticeItem(RemixIcons.Info, palette.accent, R.string.guide_notice_again, R.string.guide_notice_again_desc)
            }
        }
        // Canvas tanpa pointerInput: isi di bawahnya tetap bisa digulir.
        Canvas(Modifier.fillMaxSize()) {
            val progress = fall.value
            if (progress <= 0f || progress >= 1f) return@Canvas
            val colors = listOf(palette.accent, palette.success, palette.premium, palette.bonus)
            confetti.forEach { piece ->
                val local = ((progress - piece.delay) / (1f - piece.delay)).coerceIn(0f, 1f)
                if (local <= 0f) return@forEach
                val side = piece.size.dp.toPx()
                val center = Offset(
                    piece.x * size.width + piece.drift * 40.dp.toPx() * sin(local * 9f),
                    -side + (size.height + side * 2f) * local * (0.6f + 0.4f * local),
                )
                rotate(piece.spin * local, center) {
                    drawRect(
                        colors[piece.color],
                        topLeft = Offset(center.x - side / 2f, center.y - side / 4f),
                        size = Size(side, side / 2f),
                        alpha = ((1f - local) * 4f).coerceIn(0f, 1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun NoticeItem(icon: ImageVector, tint: Color, @StringRes title: Int, @StringRes body: Int) {
    val palette = LocalAetherPalette.current
    GroupItem {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(str(title), style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                Text(str(body), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
    }
}

// ── Adegan. Koordinat dalam satuan PHONE_WIDTH x PHONE_HEIGHT; t = 0..1 dan kembali ke keadaan awal di t = 1 ──

/** 0..1 halus di antara [from] dan [to]. */
private fun phase(t: Float, from: Float, to: Float): Float =
    FastOutSlowInEasing.transform(((t - from) / (to - from)).coerceIn(0f, 1f))

/** Naik ke 1 di [from], lalu kembali ke 0 di akhir putaran. */
private fun hold(t: Float, from: Float, length: Float = 0.12f): Float =
    phase(t, from, from + length) * (1f - phase(t, 0.92f, 1f))

private fun DrawScope.block(color: Color, x: Float, y: Float, w: Float, h: Float, corner: Float = h / 2f, alpha: Float = 1f) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(corner), alpha = alpha.coerceIn(0f, 1f))

private fun DrawScope.toggle(x: Float, y: Float, on: Float, p: AetherPalette) {
    block(lerp(p.surfaceRaised, p.accent, on), x, y, 30f, 17f)
    drawCircle(lerp(p.textMuted, p.onAccent, on), 5.5f, Offset(x + 8.5f + 13f * on, y + 8.5f))
}

private fun DrawScope.tweakRow(y: Float, on: Float, p: AetherPalette) {
    block(p.surface, 14f, y, 162f, 38f, corner = 12f)
    drawCircle(lerp(p.surfaceRaised, p.accentContainer, on), 9f, Offset(33f, y + 19f))
    block(p.textSecondary, 50f, y + 11f, 54f, 6f, alpha = 0.8f)
    block(p.textMuted, 50f, y + 22f, 38f, 5f, alpha = 0.5f)
    toggle(138f, y + 10.5f, on, p)
}

private fun DrawScope.finger(at: Offset, press: Float, p: AetherPalette, alpha: Float = 1f) {
    drawCircle(p.accent, 10f + 12f * press, at, alpha = (0.35f * (1f - press) * alpha).coerceIn(0f, 1f))
    drawCircle(p.textPrimary, 8f, at, alpha = (0.55f * alpha).coerceIn(0f, 1f))
}

private fun between(a: Offset, b: Offset, f: Float) = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)

private fun DrawScope.dashboardScene(t: Float, p: AetherPalette) {
    val gauge = hold(t, 0.05f, 0.35f)
    block(p.textSecondary, 16f, 20f, 70f, 8f)
    block(p.surface, 14f, 42f, 162f, 92f, corner = 18f)
    val ring = Offset(62f - 30f, 88f - 30f)
    drawArc(p.surfaceRaised, 135f, 270f, false, ring, Size(60f, 60f), style = Stroke(9f, cap = StrokeCap.Round))
    drawArc(p.accent, 135f, 1f + 190f * gauge, false, ring, Size(60f, 60f), style = Stroke(9f, cap = StrokeCap.Round))
    // Batang grafik bergerak terus, seperti pembacaan langsung.
    repeat(5) { i ->
        val wave = 0.5f + 0.5f * sin(t * 4f * PI.toFloat() + i * 1.1f)
        val h = 14f + 38f * wave
        block(p.accent, 110f + i * 12f, 114f - h, 7f, h, corner = 3.5f, alpha = 0.45f + 0.5f * wave)
    }
    repeat(2) { row ->
        repeat(2) { col ->
            val show = hold(t, 0.15f + 0.08f * (row * 2 + col))
            val x = 14f + col * 84f
            val y = 144f + row * 48f + (1f - show) * 16f
            block(p.surface, x, y, 78f, 42f, corner = 14f, alpha = show)
            block(p.accent, x + 12f, y + 11f, 22f, 6f, alpha = show)
            block(p.textMuted, x + 12f, y + 24f, 46f, 5f, alpha = show * 0.6f)
        }
    }
}

private fun DrawScope.tweakScene(t: Float, p: AetherPalette) {
    block(p.textSecondary, 16f, 20f, 58f, 8f)
    val starts = floatArrayOf(0.16f, 0.38f, 0.60f)
    repeat(4) { i -> tweakRow(42f + i * 46f, if (i < 3) hold(t, starts[i], 0.07f) else 0f, p) }
    val spots = Array(3) { Offset(153f, 61f + it * 46f) }
    val at = when {
        t < 0.16f -> between(Offset(120f, 230f), spots[0], phase(t, 0.02f, 0.14f))
        t < 0.38f -> between(spots[0], spots[1], phase(t, 0.25f, 0.36f))
        t < 0.60f -> between(spots[1], spots[2], phase(t, 0.47f, 0.58f))
        else -> between(spots[2], Offset(120f, 230f), phase(t, 0.72f, 0.88f))
    }
    val last = starts.lastOrNull { t >= it }
    finger(at, if (last == null) 1f else phase(t, last, last + 0.14f), p, alpha = phase(t, 0f, 0.06f) * (1f - phase(t, 0.84f, 0.92f)))
}

private fun DrawScope.gameScene(t: Float, p: AetherPalette) {
    val open = hold(t, 0.24f, 0.18f)
    block(p.textSecondary, 16f, 20f, 48f, 8f)
    repeat(3) { i -> block(p.surface, 14f + i * 56f, 42f, 50f, 50f, corner = 14f, alpha = 1f - open) }
    // Kartu game pertama membesar menjadi layar permainan.
    val w = 50f + 112f * open
    val h = 50f + 62f * open
    block(lerp(p.accentContainer, p.accent, open), 14f, 42f, w, h, corner = 14f + 6f * open)
    val center = Offset(14f + w / 2f, 42f + h / 2f)
    val s = 9f + 9f * open
    val play = Path().apply {
        moveTo(center.x - s * 0.6f, center.y - s)
        lineTo(center.x + s, center.y)
        lineTo(center.x - s * 0.6f, center.y + s)
        close()
    }
    drawPath(play, lerp(p.accent, p.onAccent, open))
    // Tweak di profil menyala satu per satu setelah game terbuka.
    repeat(3) { i ->
        val on = hold(t, 0.46f + 0.1f * i, 0.08f)
        val y = 166f + i * 26f
        drawCircle(lerp(p.surfaceRaised, p.success, on), 7f + 2f * sin(on * PI.toFloat()), Offset(27f, y + 4f))
        block(lerp(p.surfaceRaised, p.textSecondary, on), 44f, y, 70f + 40f * on, 8f)
    }
    finger(Offset(39f, 67f), phase(t, 0.18f, 0.3f), p, alpha = phase(t, 0.04f, 0.12f) * (1f - phase(t, 0.28f, 0.36f)))
}

private fun DrawScope.menuScene(t: Float, p: AetherPalette) {
    val open = phase(t, 0.14f, 0.36f) * (1f - phase(t, 0.84f, 0.98f))
    repeat(3) { block(p.textPrimary, 16f, 18f + it * 6f, 16f, 2.5f) }
    block(p.textSecondary, 44f, 21f, 64f, 8f)
    repeat(3) { block(p.surface, 14f, 46f + it * 64f, 162f, 56f, corner = 16f) }
    drawRect(Color.Black, size = Size(PHONE_WIDTH, PHONE_HEIGHT), alpha = 0.4f * open)
    val x = -130f * (1f - open)
    drawRect(p.surfaceAlt, Offset(x, 0f), Size(130f, PHONE_HEIGHT))
    block(p.accent, x + 16f, 20f, 48f, 9f)
    // Sorotan turun dari baris ke baris.
    val step = phase(t, 0.44f, 0.52f) + phase(t, 0.56f, 0.64f) + phase(t, 0.68f, 0.76f)
    block(p.accentContainer, x + 9f, 43f + step * 32f, 112f, 27f, corner = 13.5f)
    repeat(6) { i ->
        val near = (1f - (step - i).absoluteValue).coerceIn(0f, 1f)
        drawCircle(lerp(p.textMuted, p.accent, near), 6f, Offset(x + 25f, 56.5f + i * 32f))
        block(lerp(p.textMuted, p.accent, near), x + 40f, 53f + i * 32f, 44f + (i % 3) * 10f, 7f)
    }
    finger(
        Offset(6f + 120f * phase(t, 0.14f, 0.36f), 150f),
        0.3f,
        p,
        alpha = phase(t, 0.04f, 0.12f) * (1f - phase(t, 0.38f, 0.44f)),
    )
}

private fun DrawScope.resetScene(t: Float, p: AetherPalette) {
    block(p.textSecondary, 16f, 20f, 58f, 8f)
    // Mulai menyala, mati beruntun setelah tombol ditekan, lalu menyala lagi di akhir putaran.
    repeat(3) { i ->
        val off = phase(t, 0.44f + 0.06f * i, 0.52f + 0.06f * i) * (1f - phase(t, 0.92f, 1f))
        tweakRow(42f + i * 46f, 1f - off, p)
    }
    val press = sin(phase(t, 0.34f, 0.46f) * PI.toFloat())
    block(lerp(p.accentContainer, p.accent, press), 14f + 3f * press, 192f + 1.5f * press, 162f - 6f * press, 40f - 3f * press, corner = 20f)
    val center = Offset(95f, 212f)
    val ink = lerp(p.accent, p.onAccent, press)
    // Panah memutar balik satu putaran penuh.
    rotate(-360f * phase(t, 0.38f, 0.72f), center) {
        drawArc(ink, -60f, 290f, false, Offset(87f, 204f), Size(16f, 16f), style = Stroke(2.8f, cap = StrokeCap.Round))
        drawLine(ink, Offset(99f, 205f), Offset(99f, 199.5f), 2.8f, StrokeCap.Round)
        drawLine(ink, Offset(99f, 205f), Offset(104.5f, 205f), 2.8f, StrokeCap.Round)
    }
    val reach = phase(t, 0.14f, 0.32f)
    finger(between(Offset(165f, 262f), Offset(128f, 214f), reach), phase(t, 0.38f, 0.52f), p, alpha = reach * (1f - phase(t, 0.5f, 0.6f)))
}
