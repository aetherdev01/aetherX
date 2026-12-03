package com.aether.x.ui.onboarding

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.launch

/**
 * Arah buka "buku": -1 = sisi bawah halaman terangkat ke ARAH PENONTON lalu naik,
 * +1 = sebaliknya. Kalau di device halaman terlihat terbuka ke arah yang salah, balik tanda ini.
 */
private const val STAGE_SETUP = 0     // halaman 1: pengaturan izin
private const val STAGE_REVEALED = 1  // onboarding selesai, Dashboard aktif

/**
 * Alur onboarding 2 halaman:
 *  1. [PermissionSetupScreen] — begitu semua pemeriksaan selesai, otomatis pindah ke halaman 2
 *     (tombol bawah juga membawa ke halaman 2 untuk mode terbatas).
 *  2. Dashboard — dibuka langsung setelah pemeriksaan izin selesai.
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
    var setupVisible by remember { mutableStateOf(stage == STAGE_SETUP) }

    // Guard supaya auto-advance dan tap tombol tidak berjalan dua kali.
    var advancing by remember { mutableIntStateOf(0) }
    val goToCurtain: () -> Unit = {
        if (stage == STAGE_SETUP && advancing == 0) {
            advancing = 1
            scope.launch {
                onSetupDone()
                stage = STAGE_REVEALED
                setupVisible = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // ── Lapis bawah: Dashboard (hidup; terlihat menembus kaca layer) ──
        if (stage != STAGE_SETUP) {
            Box(modifier = Modifier.fillMaxSize()) { dashboard() }
        }

        // ── Lapis atas: halaman Setup — terbuka seperti buku dari bawah ke atas ──
        if (setupVisible) {
            val pageColor = LocalAetherPalette.current.bg
            Box(modifier = Modifier.fillMaxSize().background(pageColor)) {
                PermissionSetupScreen(
                    onContinue = goToCurtain,
                    requireAccessToContinue = true,
                    onAllComplete = goToCurtain,
                )
            }
        }
    }
}
