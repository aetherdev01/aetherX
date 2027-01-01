package com.aether.x.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.BuildConfig
import com.aether.x.R
import com.aether.x.ui.components.AetherBackground
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.components.LocalReduceMotionEnabled

private const val WORDMARK = "AETHERX"

/** Layar pembuka. Pemeriksaan identitas perangkat tetap berjalan di [SplashViewModel]. */
@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SplashViewModel = viewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    val colors = MaterialTheme.colorScheme
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current

    val logoEntrance = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val textEntrance = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val exit = remember { Animatable(0f) }

    LaunchedEffect(Unit) { logoEntrance.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
    LaunchedEffect(Unit) { textEntrance.animateTo(1f, tween(750, delayMillis = 120, easing = LinearEasing)) }
    LaunchedEffect(uiState.finished) {
        if (uiState.finished) {
            if (!reduceMotion) exit.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
            onSplashFinished()
        }
    }

    AetherBackground(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(palette.bg, palette.accentContainer.copy(alpha = 0.55f), palette.bg)))
                .graphicsLayer {
                    alpha = 1f - exit.value
                    scaleX = 1f + exit.value * 0.12f
                    scaleY = 1f + exit.value * 0.12f
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            ) {
                SplashLogo(
                    entrance = { logoEntrance.value },
                    spinning = !uiState.failed && !reduceMotion,
                )
                Spacer(Modifier.height(30.dp))
                // Huruf muncul berurutan dari bawah.
                Row {
                    WORDMARK.forEachIndexed { index, letter ->
                        Text(
                            text = letter.toString(),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 3.sp,
                            color = if (index == WORDMARK.lastIndex) colors.primary else colors.onBackground,
                            modifier = Modifier.graphicsLayer {
                                val start = index * 0.09f
                                val p = FastOutSlowInEasing.transform(((textEntrance.value - start) / 0.42f).coerceIn(0f, 1f))
                                alpha = p
                                translationY = (1f - p) * 26.dp.toPx()
                            },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.splash_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { alpha = ((textEntrance.value - 0.6f) / 0.4f).coerceIn(0f, 1f) },
                )
                Spacer(Modifier.height(28.dp))
                Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.TopCenter) {
                    AnimatedContent(
                        targetState = uiState.failed,
                        transitionSpec = {
                            (fadeIn(tween(260)) + slideInVertically(spring(0.75f, Spring.StiffnessMediumLow)) { it / 3 }) togetherWith fadeOut(tween(140))
                        },
                        label = "splashStatus",
                    ) { failed ->
                        if (failed) SplashError(onRetry = viewModel::retry)
                    }
                }
            }
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/** Logo dengan busur yang mengorbit dan gelombang halus selama pemeriksaan berjalan. */
@Composable
private fun SplashLogo(entrance: () -> Float, spinning: Boolean) {
    val palette = LocalAetherPalette.current
    val transition = if (spinning) rememberInfiniteTransition(label = "splash") else null
    val orbit = transition?.animateFloat(0f, 360f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "orbit")
    val wave = transition?.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "wave")
    Box(
        modifier = Modifier
            .size(190.dp)
            .graphicsLayer {
                val p = entrance()
                alpha = p.coerceIn(0f, 1f)
                scaleX = 0.6f + 0.4f * p
                scaleY = 0.6f + 0.4f * p
            }
            .drawBehind {
                wave?.value?.let { w ->
                    repeat(2) { i ->
                        val p = (w + i * 0.5f) % 1f
                        drawCircle(palette.accent.copy(alpha = 0.16f * (1f - p)), radius = size.minDimension * (0.34f + 0.3f * p))
                    }
                }
                val ring = 156.dp.toPx()
                val topLeft = Offset((size.width - ring) / 2, (size.height - ring) / 2)
                val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                drawArc(palette.accent.copy(alpha = 0.16f), 0f, 360f, false, topLeft, Size(ring, ring), style = stroke)
                orbit?.value?.let { a ->
                    drawArc(palette.accent, a, 84f, false, topLeft, Size(ring, ring), style = stroke)
                    drawArc(palette.accent.copy(alpha = 0.45f), a + 180f, 36f, false, topLeft, Size(ring, ring), style = stroke)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(116.dp).clip(RoundedCornerShape(40.dp)).background(palette.accent),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.logo),
                contentDescription = stringResource(R.string.app_name),
                colorFilter = ColorFilter.tint(palette.onAccent),
                modifier = Modifier.size(74.dp),
            )
        }
    }
}

@Composable
private fun SplashError(onRetry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.splash_verifikasi_perangkat_belum_berhasil),
            style = MaterialTheme.typography.titleMedium, color = colors.onBackground, textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.splash_periksa_koneksi_internet_lalu_coba),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = onRetry) {
            Icon(RemixIcons.Refresh, null, Modifier.size(18.dp))
            Text(stringResource(R.string.splash_coba_lagi), Modifier.padding(start = 8.dp))
        }
    }
}
