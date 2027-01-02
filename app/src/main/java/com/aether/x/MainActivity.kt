package com.aether.x

import kotlinx.coroutines.delay
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.screenEnter
import com.aether.x.ui.components.screenExit
import com.aether.x.ui.components.UnlockTransition
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.aether.x.ui.components.InternetRequiredGate
import androidx.compose.ui.Modifier
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aether.x.BuildConfig
import com.aether.x.core.ads.FallbackInterstitialAdManager
import com.aether.x.core.ads.UnityRewardedAdManager
import com.aether.x.core.monitor.GameProfileMonitorService
import com.aether.x.core.notification.AetherXNotifier
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.data.AetherXPreferences
import com.aether.x.data.AppPreferences
import com.aether.x.data.LicenseRepository
import com.aether.x.data.DarkModePref
import com.aether.x.ui.main.MainScreen
import com.aether.x.ui.maintenance.MaintenanceGate
import com.aether.x.ui.navigation.AetherXRoutes
import com.aether.x.ui.onboarding.OnboardingFlow
import com.aether.x.ui.onboarding.PermissionSetupScreen
import com.aether.x.ui.onboarding.SplashScreen
import com.aether.x.ui.theme.AetherXTheme
import com.aether.x.ui.update.UpdateGate
import kotlinx.coroutines.flow.Flow
import com.aether.x.core.locale.LocaleManager
import android.content.Context

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestSmoothestDisplayMode()

        var keepSplashScreen = true
        splashScreen.setKeepOnScreenCondition { keepSplashScreen }

        setContent {
            val preferences = remember { AetherXPreferences(applicationContext) }
            val nullablePrefsFlow: Flow<AppPreferences?> = preferences.preferences
            val appPrefs by nullablePrefsFlow.collectAsStateWithLifecycle(initialValue = null)

            LaunchedEffect(appPrefs) {
                if (appPrefs != null) keepSplashScreen = false
            }

            // SDK iklan dimuat setelah layar pertama tampil, dan interstitial hanya untuk non-member.
            val isMember = appPrefs?.isMembershipActive
            LaunchedEffect(isMember) {
                if (isMember == null) return@LaunchedEffect
                delay(1_200L)
                (AetherXApp.rewardedAdManager as? UnityRewardedAdManager)?.initialize(applicationContext)
                if (!isMember) {
                    (AetherXApp.interstitialAdManager as? FallbackInterstitialAdManager)?.initialize(applicationContext)
                }
            }

            appPrefs?.let { prefsValue ->
                val systemDark = isSystemInDarkTheme()
                val darkTheme = when (prefsValue.darkModePref) {
                    DarkModePref.SYSTEM -> systemDark
                    DarkModePref.LIGHT -> false
                    DarkModePref.DARK -> true
                }

                // Ikon status bar & navigation bar mengikuti tema APP (bukan tema
                // sistem), supaya tetap terbaca saat tema app dan HP berbeda.
                SideEffect {
                    val barStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                }

                AetherXTheme(
                    darkTheme = darkTheme,
                    accent = com.aether.x.data.AccentPreset.SKY,
                    customAccentArgb = null,
                    blurStrength = prefsValue.blurStrength,
                    liquidGlassLevel = prefsValue.liquidGlassLevel,
                    hapticsEnabled = prefsValue.hapticsEnabled,
                    reduceMotionEnabled = prefsValue.reduceMotionEnabled,
                ) {
                    AetherXRoot(
                        onboardingCompleted = prefsValue.onboardingCompleted,
                        preferences = preferences,
                        appPrefs = prefsValue,
                    )
                }
            }
        }
    }
}

/** Minta refresh rate tertinggi pada resolusi yang sedang dipakai. Sistem tetap boleh menurunkannya. */
private fun ComponentActivity.requestSmoothestDisplayMode() {
    val screen = display ?: return
    val current = screen.mode
    val best = screen.supportedModes
        .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
        .maxByOrNull { it.refreshRate } ?: return
    if (best.refreshRate <= current.refreshRate + 1f) return
    window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
}

private const val LICENSE_REFRESH_MILLIS = 60 * 60 * 1_000L
private const val LICENSE_RETRY_MILLIS = 60_000L

@Composable
private fun AetherXRoot(
    onboardingCompleted: Boolean,
    preferences: AetherXPreferences,
    appPrefs: AppPreferences,
) {
    val navController = rememberNavController()

    val startDestination = AetherXRoutes.SPLASH_MAIN

    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                PrivilegeManager.refreshAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val licenses = LicenseRepository(context)
        while (true) {
            val checked = licenses.refreshCache(preferences)
            delay(if (checked) LICENSE_REFRESH_MILLIS else LICENSE_RETRY_MILLIS)
        }
    }

    val privilegeStatus by PrivilegeManager.status.collectAsStateWithLifecycle()
    LaunchedEffect(privilegeStatus.rootGranted) {
        // Butuh berjalan meski belum ada profil tweak: service yang sama juga
        // merekam sesi game otomatis. Sampling metrik dibuat berkala dan ringan.
        val isRoot = privilegeStatus.rootGranted
        if (isRoot) {
            GameProfileMonitorService.start(context)
        } else {
            GameProfileMonitorService.stop(context)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
    val reduceMotion = LocalReduceMotionEnabled.current
    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { screenEnter(1, reduceMotion) },
        exitTransition = { screenExit(1, reduceMotion) },
        popEnterTransition = { screenEnter(-1, reduceMotion) },
        popExitTransition = { screenExit(-1, reduceMotion) },
    ) {
        composable(AetherXRoutes.SPLASH_MAIN) {
            // Splash memakai tema aplikasi yang sudah dipilih user (terang/gelap + aksen).
            if (onboardingCompleted) {
                // Setiap aplikasi dibuka, splash terangkat seperti layar kunci dan membuka Dashboard.
                var unlocked by rememberSaveable { mutableStateOf(false) }
                UnlockTransition(
                    unlocked = unlocked,
                    dashboard = {
                        MainScreen(
                            onManageAccess = { navController.navigate(AetherXRoutes.MANAGE_ACCESS) },
                        )
                    },
                ) {
                    SplashScreen(onSplashFinished = { unlocked = true }, fadeOutAtEnd = false)
                }
            } else {
                SplashScreen(
                    onSplashFinished = {
                        navController.navigate(AetherXRoutes.PERMISSION_ONBOARDING) {
                            popUpTo(AetherXRoutes.SPLASH_MAIN) { inclusive = true }
                        }
                    },
                )
            }
        }
        composable(AetherXRoutes.PERMISSION_ONBOARDING) {
            // Dashboard dikomposisi di dalam alur ini supaya tidak ada kedipan saat layar
            // persiapan terangkat — jadi tidak perlu navigate ke MAIN lagi.
            OnboardingFlow(
                onSetupDone = {
                    preferences.setOnboardingCompleted(true)
                    // Onboarding baru = instalasi baru, bukan update dari versi lama —
                    // jangan tampilkan sheet "Apa yang Baru" ke user yang belum pernah
                    // pakai versi sebelumnya (lihat WhatsNewViewModel). Disimpan SEBELUM
                    // Dashboard dikomposisi di belakang layer.
                    preferences.setLastSeenChangelogVersionCode(BuildConfig.VERSION_CODE)
                    // Tidak tampil bila izin notifikasi belum diberikan.
                    AetherXNotifier.notify(
                        context = context,
                        kind = AetherXNotifier.NotificationKind.GENERAL,
                        title = context.getString(R.string.guide_notif_title),
                        text = context.getString(R.string.guide_notif_text),
                        bigText = context.getString(R.string.guide_notif_text),
                    )
                },
                dashboard = {
                    MainScreen(
                        onManageAccess = { navController.navigate(AetherXRoutes.MANAGE_ACCESS) },
                    )
                },
            )
        }
        composable(AetherXRoutes.MANAGE_ACCESS) {
            PermissionSetupScreen(
                onContinue = { navController.popBackStack() },
                stepByStep = false,
            )
        }
    }
    }

    // Pengguna baru diminta root di dalam persiapan; layar ini untuk yang rootnya hilang atau ditolak.
    if (onboardingCompleted) com.aether.x.ui.onboarding.RootRequiredGate()

    MaintenanceGate()

    UpdateGate()
    InternetRequiredGate()
}
