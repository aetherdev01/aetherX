package com.aether.x.ui.main

import com.aether.x.ui.tweak.KernelTrialBar
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import com.aether.x.ui.components.IconBadge
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.CompositionLocalProvider
import com.aether.x.ui.components.LocalCollapsibleCards
import com.aether.x.ui.theme.LocalAetherPalette
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.aether.x.ui.icons.RemixIcons
import androidx.compose.ui.draw.drawWithContent
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.fillMaxWidth
import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.AetherXApp
import com.aether.x.data.OnlinePresenceRepository
import com.aether.x.R
import com.aether.x.ui.about.AboutScreen
import com.aether.x.ui.components.AdBlockGate
import com.aether.x.ui.components.AetherBackground
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.screenEnter
import com.aether.x.ui.components.screenExit
import com.aether.x.ui.components.unlockItem
import com.aether.x.ui.membership.MembershipScreen
import com.aether.x.ui.onboarding.GuideScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.saveable.rememberSaveable
import com.aether.x.ui.settings.SettingsScreen
import com.aether.x.ui.tweak.TweakScreen
import com.aether.x.ui.tweak.TweakViewModel
import com.aether.x.ui.whatsnew.WhatsNewDialog
import kotlinx.coroutines.launch

private enum class MainTab { HOME, TWEAK, GAME, SETTINGS }

private enum class SettingsPage { ROOT, MEMBERSHIP, ABOUT }

@Composable
fun MainScreen(
    onManageAccess: () -> Unit,
) {
    // Disimpan lewat rememberSaveable: ganti bahasa memuat ulang Activity, halaman harus tetap sama.
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var gameAdvanced by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = gameAdvanced && selectedTab == MainTab.GAME) { gameAdvanced = false }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.ROOT) }
    var guideOpen by rememberSaveable { mutableStateOf(false) }

    // Counter event, bukan Boolean, supaya setiap tap Dashboard dianggap
    // sebagai perintah baru—even ketika tab utama memang sudah Dashboard.
    // Ini memungkinkan TweakScreen mereset sub-tab internalnya ke HOME.
    var dashboardRequest by remember { mutableIntStateOf(0) }

    val tweakViewModel: TweakViewModel = viewModel()
    val tweakState by tweakViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val reduceMotion = LocalReduceMotionEnabled.current

    WhatsNewDialog()

    // ── Iklan interstitial: trigger "kembali ke aplikasi" ──────────────────
    // Dipicu saat user kembali ke app setelah ditinggal >= 20 detik (bukan
    // saat cold start, dan tidak pernah memblokir UI). Cooldown + pengecualian
    // member ditegakkan di InterstitialAdGate.
    val lifecycleOwner = LocalLifecycleOwner.current
    val onlinePresence = remember(context.applicationContext) {
        OnlinePresenceRepository()
    }
    val onlineUserCount by onlinePresence.onlineCount.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner, onlinePresence) {
        val presenceObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> onlinePresence.setForeground(true)
                Lifecycle.Event.ON_STOP -> onlinePresence.setForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(presenceObserver)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            onlinePresence.setForeground(true)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(presenceObserver)
            onlinePresence.close()
        }
    }

    DisposableEffect(lifecycleOwner) {
        var stoppedAt = 0L
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> stoppedAt = System.currentTimeMillis()
                Lifecycle.Event.ON_START -> {
                    val away = if (stoppedAt == 0L) 0L else System.currentTimeMillis() - stoppedAt
                    val activity = context as? Activity
                    if (activity != null && away > 0L) {
                        scope.launch {
                            AetherXApp.interstitialAdGate.onReturnToApp(
                                activity = activity,
                                isMember = tweakViewModel.state.value.isMembershipActive,
                                awayMillis = away,
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val navItems = remember {
        MainTab.entries.toList()
    }

    // stringResource() harus dipanggil di scope @Composable biasa, lalu dipakai
    // sebagai key remember supaya list tidak dibangun ulang di tiap recompose.
    val dashboardLabel = stringResource(R.string.nav_bottom_dashboard)
    val tweakLabel = stringResource(R.string.nav_tab_tweak)
    val gameLabel = stringResource(R.string.nav_tab_game)
    val membershipLabel = stringResource(R.string.nav_membership)
    val aboutLabel = stringResource(R.string.nav_about)
    val guideLabel = stringResource(R.string.guide_menu)
    val settingsLabel = stringResource(R.string.nav_settings)

    val tabAccent = MaterialTheme.colorScheme.primary
    val navBarItems = remember(dashboardLabel, tweakLabel, gameLabel, settingsLabel, tabAccent) {
        listOf(
            AetherNavItem(RemixIcons.SpaceDashboard, dashboardLabel, tabAccent, RemixIcons.SpaceDashboardFill),
            AetherNavItem(RemixIcons.Tune, tweakLabel, tabAccent, RemixIcons.TuneFill),
            AetherNavItem(RemixIcons.SportsEsports, gameLabel, tabAccent, RemixIcons.SportsEsportsFill),
            AetherNavItem(RemixIcons.Settings, settingsLabel, tabAccent, RemixIcons.SettingsFill),
        )
    }

    BackHandler(enabled = selectedTab == MainTab.SETTINGS && settingsPage != SettingsPage.ROOT) {
        settingsPage = SettingsPage.ROOT
    }

    AdBlockGate(
        isMember = tweakState.isMembershipActive,
        suppress = selectedTab == MainTab.SETTINGS && settingsPage == SettingsPage.MEMBERSHIP,
        onOpenMembership = {
            selectedTab = MainTab.SETTINGS
            settingsPage = SettingsPage.MEMBERSHIP
        },
    )

    AetherBackground {
    // Konten layar direkam supaya kaca navbar bisa mem-blur isi di belakangnya.
    val contentBackdrop = rememberLayerBackdrop()
    // Navbar sembunyi saat scroll ke bawah, muncul lagi saat scroll ke atas.
    val barVisible = remember { mutableStateOf(true) }
    val barScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y < -4f) barVisible.value = false
                else if (consumed.y > 4f || available.y > 4f) barVisible.value = true
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(selectedTab, settingsPage) { barVisible.value = true }
    val barHidden by animateFloatAsState(
        targetValue = if (barVisible.value) 0f else 1f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        label = "navbarHide",
    )
    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            AetherBottomNavBar(
                items = navBarItems,
                contentBackdrop = contentBackdrop,
                modifier = Modifier
                    .unlockItem(6)
                    // Navbar yang sudah tersembunyi tidak digambar, jadi blur kacanya tidak ikut dihitung saat scroll.
                    .drawWithContent { if (barHidden < 0.999f) drawContent() }
                    .graphicsLayer { translationY = barHidden * (size.height + 48.dp.toPx()) },
                selectedIndex = navItems.indexOf(selectedTab),
                onSelect = { index ->
                    val tab = navItems[index]
                    selectedTab = tab
                    settingsPage = SettingsPage.ROOT
                    if (tab == MainTab.HOME) dashboardRequest++
                },
            )
        },
    ) { padding ->
        AnimatedContent(
            modifier = Modifier.fillMaxSize().nestedScroll(barScroll).layerBackdrop(contentBackdrop),
            targetState = selectedTab to settingsPage,
            transitionSpec = {
                // Geser mengikuti arah tab / kedalaman halaman.
                val from = initialState.first.ordinal * 10 + initialState.second.ordinal
                val to = targetState.first.ordinal * 10 + targetState.second.ordinal
                val dir = if (to >= from) 1 else -1
                screenEnter(dir, reduceMotion) togetherWith screenExit(dir, reduceMotion)
            },
            label = "mainTabContent",
        ) { (tab, page) ->
            when (tab) {
                MainTab.GAME -> if (gameAdvanced) {
                    TweakScreen(contentPadding = padding, viewModel = tweakViewModel, startRoute = "GAME_PROFILE")
                } else {
                    com.aether.x.ui.tweak.GameHubScreen(padding) { gameAdvanced = true }
                }
                MainTab.HOME, MainTab.TWEAK ->
                    // Tweak & Game: tiap bagian tampil sebagai baris menu yang bisa dibuka.
                    CompositionLocalProvider(LocalCollapsibleCards provides (tab != MainTab.HOME)) {
                        TweakScreen(
                    contentPadding = padding,
                    viewModel = tweakViewModel,
                    dashboardRequest = if (tab == MainTab.HOME) dashboardRequest else 0,
                    onlineUserCount = onlineUserCount,
                    startRoute = when (tab) {
                        MainTab.TWEAK -> "TWEAK"
                        MainTab.GAME -> "GAME_PROFILE"
                        else -> "DASHBOARD"
                    },
                )
                    }
                MainTab.SETTINGS -> CompositionLocalProvider(LocalCollapsibleCards provides true) {
                    when (page) {
                    SettingsPage.MEMBERSHIP -> MembershipScreen(contentPadding = padding)
                    SettingsPage.ABOUT -> AboutScreen(contentPadding = padding)
                    SettingsPage.ROOT -> SettingsScreen(
                        contentPadding = padding,
                        onManageAccess = onManageAccess,
                        header = {
                            SettingsLink(RemixIcons.WorkspacePremium, membershipLabel) {
                                settingsPage = SettingsPage.MEMBERSHIP
                            }
                            SettingsLink(RemixIcons.Info, aboutLabel) { settingsPage = SettingsPage.ABOUT }
                            SettingsLink(RemixIcons.RocketLaunch, guideLabel) { guideOpen = true }
                        },
                    )
                }
                }
            }
        }
    }
        KernelTrialBar(
            modifier = Modifier.align(Alignment.BottomCenter),
            onKept = {
                (context as? Activity)?.let { activity ->
                    scope.launch {
                        AetherXApp.interstitialAdGate.maybeShow(activity, tweakViewModel.state.value.isMembershipActive)
                    }
                }
            },
        )
        // Panduan yang dibuka ulang menutupi seluruh layar, termasuk navbar.
        AnimatedVisibility(
            visible = guideOpen,
            enter = screenEnter(1, reduceMotion),
            exit = screenExit(-1, reduceMotion),
        ) {
            GuideScreen(newInstall = false, onFinish = { guideOpen = false })
        }
    }
}

@Composable
private fun SettingsLink(icon: ImageVector, title: String, onClick: () -> Unit) {
    val source = rememberPressScaleInteractionSource()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(source)
            .aetherCardSurface(RoundedCornerShape(28.dp))
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconBadge(icon)
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Icon(RemixIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
