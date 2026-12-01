package com.aether.x.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.theme.LocalAetherPalette
import kotlin.math.cos
import kotlinx.coroutines.launch

/** Direction of the setup page flip around its top edge. */
private const val BOOK_FLIP_DIRECTION = -1f
private const val BOOK_FLIP_MS = 760
private val BookEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

private fun GraphicsLayerScope.bookFlip(e: Float, density: Float) {
    transformOrigin = TransformOrigin(0.5f, 0f)
    cameraDistance = 14f * density
    rotationX = BOOK_FLIP_DIRECTION * 90f * e
}

private const val STAGE_SETUP = 0
private const val STAGE_REVEALED = 1

/**
 * First-run setup. When permissions are complete, the setup page flips away
 * directly to the Dashboard; there is no intermediate glass overlay screen.
 * Dashboard is composed underneath the page once, avoiding a second navigation
 * or a blank frame during the hand-off.
 */
@Composable
fun OnboardingFlow(
    onSetupDone: suspend () -> Unit,
    dashboard: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotionEnabled.current
    val scope = rememberCoroutineScope()

    var stage by rememberSaveable { mutableIntStateOf(STAGE_SETUP) }
    val reveal = remember { Animatable(if (stage == STAGE_SETUP) 0f else 1f) }
    var setupVisible by remember { mutableStateOf(stage == STAGE_SETUP) }
    var advancing by remember { mutableIntStateOf(0) }

    val finishSetup: () -> Unit = {
        if (stage == STAGE_SETUP && advancing == 0) {
            advancing = 1
            scope.launch {
                onSetupDone()
                // Compose the Dashboard below the setup page before its first flip frame.
                stage = STAGE_REVEALED
                if (!reduceMotion) repeat(2) { withFrameNanos { } }
                reveal.animateTo(
                    targetValue = 1f,
                    animationSpec = if (reduceMotion) tween(120)
                    else tween(BOOK_FLIP_MS, easing = BookEasing),
                )
                setupVisible = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (stage == STAGE_REVEALED) {
            Box(Modifier.fillMaxSize()) { dashboard() }
        }

        if (setupVisible) {
            if (!reduceMotion) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val progress = reveal.value.coerceIn(0f, 1f)
                            if (progress <= 0.001f) return@drawBehind
                            val edge = size.height * cos(Math.toRadians(90.0 * progress)).toFloat()
                            val reach = 112.dp.toPx()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.38f * (1f - progress)),
                                        Color.Transparent,
                                    ),
                                    startY = edge,
                                    endY = edge + reach,
                                ),
                                topLeft = Offset(0f, edge),
                                size = Size(size.width, reach),
                            )
                        },
                )
            }

            val density = LocalDensity.current.density
            val pageColor = LocalAetherPalette.current.bg
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val progress = reveal.value.coerceIn(0f, 1f)
                        if (reduceMotion) {
                            alpha = 1f - progress
                        } else {
                            bookFlip(progress, density)
                            compositingStrategy = CompositingStrategy.Offscreen
                            alpha = if (progress >= 0.995f) 0f else 1f
                        }
                    }
                    .background(pageColor),
            ) {
                PermissionSetupScreen(
                    onContinue = finishSetup,
                    requireAccessToContinue = true,
                    onAllComplete = finishSetup,
                )
            }

            if (!reduceMotion) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val progress = reveal.value.coerceIn(0f, 1f)
                            bookFlip(progress, density)
                            alpha = if (progress >= 0.995f) 0f else 0.42f * progress * progress
                        }
                        .background(Color.Black),
                )
            }
        }
    }
}
