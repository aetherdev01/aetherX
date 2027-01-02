package com.aether.x.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.UnlockTransition
import com.aether.x.ui.components.screenEnter
import com.aether.x.ui.components.screenExit
import kotlinx.coroutines.launch

/**
 * [PermissionSetupScreen] langkah demi langkah, lanjut ke [GuideScreen], lalu membuka Dashboard lewat
 * [UnlockTransition]. Posisi alur disimpan lewat rememberSaveable agar aman saat rotasi.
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

    var guideOpen by rememberSaveable { mutableStateOf(false) }
    var unlocked by rememberSaveable { mutableStateOf(false) }
    // Guard supaya dua ketukan cepat tidak berjalan dua kali.
    var finishing by remember { mutableStateOf(false) }

    UnlockTransition(unlocked = unlocked, dashboard = dashboard) {
        AnimatedContent(
            targetState = guideOpen,
            transitionSpec = { screenEnter(1, reduceMotion) togetherWith screenExit(1, reduceMotion) },
            label = "onboardingStage",
        ) { guide ->
            if (guide) {
                GuideScreen(
                    newInstall = true,
                    onFinish = {
                        if (!finishing) {
                            finishing = true
                            scope.launch {
                                onSetupDone()
                                unlocked = true
                            }
                        }
                    },
                )
            } else {
                PermissionSetupScreen(onContinue = { guideOpen = true }, stepByStep = true)
            }
        }
    }
}
