package com.aether.x.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.BuildConfig
import com.aether.x.R
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette

private val LogoSize = 176.dp

/** Kemiringan garis tebas pada logo; tepi isian bergerak searah garis ini. */
private const val SLASH = 0.8f

/**
 * Layar pembuka: satu logo di latar polos, terisi warna aksen dengan tepi miring mengikuti
 * kemajuan pemeriksaan perangkat di [SplashViewModel].
 */
@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit,
    modifier: Modifier = Modifier,
    /** false bila layar ini akan terangkat utuh: logo tetap tampil, tidak memudar lebih dulu. */
    fadeOutAtEnd: Boolean = true,
    viewModel: SplashViewModel = viewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current

    val fill = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val name = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val exit = remember { Animatable(0f) }

    LaunchedEffect(Unit) { name.animateTo(1f, tween(480, delayMillis = 220, easing = FastOutSlowInEasing)) }
    LaunchedEffect(uiState.finished, if (uiState.finished) 1f else uiState.progress) {
        if (!uiState.finished) {
            if (!reduceMotion) fill.animateTo(uiState.progress.coerceIn(0f, 0.9f), tween(700, easing = FastOutSlowInEasing))
            return@LaunchedEffect
        }
        if (!reduceMotion) {
            fill.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
            if (fadeOutAtEnd) exit.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        }
        onSplashFinished()
    }

    Box(modifier.fillMaxSize().background(palette.bg)) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = 1f - exit.value
                scaleX = 1f + exit.value * 0.06f
                scaleY = scaleX
            },
        ) {
            SplashLogo(fill = { fill.value }, modifier = Modifier.align(Alignment.Center))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = LogoSize / 2 + 36.dp)
                    .graphicsLayer {
                        alpha = name.value
                        translationY = (1f - name.value) * 14.dp.toPx()
                    },
            )
            Box(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 32.dp, vertical = 28.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (!uiState.failed) {
                    Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.failed,
                    enter = fadeIn() + slideInVertically { it / 3 },
                    exit = fadeOut(),
                ) { SplashError(onRetry = viewModel::retry) }
            }
        }
    }
}

@Composable
private fun SplashLogo(fill: () -> Float, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    val painter = painterResource(R.drawable.logo)
    val path = remember { Path() }
    Box(modifier.size(LogoSize)) {
        Image(
            painter, null, Modifier.fillMaxSize(),
            colorFilter = ColorFilter.tint(palette.textPrimary.copy(alpha = 0.14f)),
        )
        Image(
            painter, stringResource(R.string.app_name),
            Modifier.fillMaxSize().drawWithContent {
                val slant = size.height * SLASH
                val edge = -slant + (size.width + slant) * fill()
                path.rewind()
                path.moveTo(-slant, 0f)
                path.lineTo(edge + slant, 0f)
                path.lineTo(edge, size.height)
                path.lineTo(-slant, size.height)
                path.close()
                clipPath(path) { this@drawWithContent.drawContent() }
            },
            colorFilter = ColorFilter.tint(palette.accent),
        )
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
