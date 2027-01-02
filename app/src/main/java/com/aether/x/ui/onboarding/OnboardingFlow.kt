package com.aether.x.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.LocalUnlockReveal
import com.aether.x.ui.components.UnlockReveal
import com.aether.x.ui.components.screenEnter
import com.aether.x.ui.components.screenExit
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Terangkat seolah didorong jari, lalu melambat. */
private val LiftEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

private const val STAGE_SETUP = 0     // langkah persiapan
private const val STAGE_GUIDE = 1     // panduan fitur dan ucapan selamat
private const val STAGE_REVEALED = 2  // onboarding selesai, Dashboard aktif

/**
 * [PermissionSetupScreen] langkah demi langkah, lanjut ke [GuideScreen], lalu terangkat ke atas dan
 * membuka Dashboard seperti layar kunci: header, kartu, dan navbar muncul bertahap.
 *
 * Stage disimpan lewat rememberSaveable agar status onboarding aman saat rotasi.
 *
 * @param onSetupDone dipanggil (dan ditunggu) SEBELUM Dashboard dikomposisi — dipakai untuk
 *   menyimpan onboardingCompleted & versi changelog agar dialog "Apa yang Baru" tidak muncul
 *   di instalasi baru.
 * @param dashboard konten Dashboard (MainScreen).
 */
@Composable
fun OnboardingFlow(
    onSetupDone: suspend () -> Unit,
    dashboard: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotionEnabled.current
    val scope = rememberCoroutineScope()

    var stage by rememberSaveable { mutableIntStateOf(STAGE_SETUP) }
    var setupVisible by remember { mutableStateOf(stage != STAGE_REVEALED) }

    val reveal = remember { UnlockReveal(done = stage == STAGE_REVEALED) }

    // Guard supaya dua ketukan cepat tidak berjalan dua kali.
    var advancing by remember { mutableIntStateOf(0) }
    val finishGuide: () -> Unit = {
        if (stage == STAGE_GUIDE && advancing == 0) {
            advancing = 1
            scope.launch {
                onSetupDone()
                stage = STAGE_REVEALED
                // Dashboard disusun dulu di balik layer; kerja beratnya selesai sebelum animasi mulai.
                repeat(3) { withFrameNanos { } }
                delay(100)
                setupVisible = false
                if (!reduceMotion) {
                    delay(90)
                    reveal.play()
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // ── Lapis bawah: Dashboard (hidup; terlihat menembus kaca layer) ──
        if (stage == STAGE_REVEALED) {
            CompositionLocalProvider(LocalUnlockReveal provides if (reduceMotion) null else reveal) {
                Box(modifier = Modifier.fillMaxSize()) { dashboard() }
            }
        }

        // ── Lapis atas: Setup dan panduan — terangkat ke atas dan membuka Dashboard ──
        AnimatedVisibility(
            visible = setupVisible,
            enter = EnterTransition.None,
            exit = if (reduceMotion) ExitTransition.None
            else slideOutVertically(tween(640, easing = LiftEasing)) { -it } + fadeOut(tween(300, delayMillis = 120)),
        ) {
            val pageColor = LocalAetherPalette.current.bg
            Box(modifier = Modifier.fillMaxSize().background(pageColor)) {
                // Tetap menampilkan panduan selama layer terangkat, jadi hanya STAGE_SETUP yang dibedakan.
                AnimatedContent(
                    targetState = stage != STAGE_SETUP,
                    transitionSpec = { screenEnter(1, reduceMotion) togetherWith screenExit(1, reduceMotion) },
                    label = "onboardingStage",
                ) { guide ->
                    if (guide) {
                        GuideScreen(newInstall = true, onFinish = finishGuide)
                    } else {
                        PermissionSetupScreen(
                            onContinue = { if (stage == STAGE_SETUP) stage = STAGE_GUIDE },
                            stepByStep = true,
                        )
                    }
                }
            }
        }
    }
}
