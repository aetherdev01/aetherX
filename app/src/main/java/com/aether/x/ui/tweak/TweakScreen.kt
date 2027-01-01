package com.aether.x.ui.tweak

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.data.CpuGovernor
import com.aether.x.ui.appmanager.AppManagerScreen
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.SectionCard
import com.aether.x.ui.components.StatusPill
import com.aether.x.ui.components.TweakDropdown
import com.aether.x.ui.components.TweakSlider
import com.aether.x.ui.components.TweakSwitch
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.components.withoutBottom
import com.aether.x.ui.dashboard.DashboardViewModel
import com.aether.x.ui.dashboard.KernelStyleDashboard
import com.aether.x.ui.dashboard.RamCleanerCard
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.monitor.GameMonitorScreen
import com.aether.x.ui.monitor.RootMonitorSection
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TweakScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: TweakViewModel = viewModel(),
    dashboardRequest: Int = 0,
    onlineUserCount: Int = -1,
    startRoute: String = "DASHBOARD",
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val privilegeStatus by PrivilegeManager.status.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    val dashboardViewModel: DashboardViewModel = viewModel()
    val dashboardState by dashboardViewModel.state.collectAsStateWithLifecycle()
    val gameProfileViewModel: GameProfileViewModel = viewModel()

    val context = LocalContext.current
    val activity = context as? Activity

    var selectedSubTab by remember { mutableStateOf(TweakSubTab.valueOf(startRoute)) }

    // Bottom tab Dashboard adalah perintah untuk kembali ke HOME/Dashboard,
    // bukan sekadar memilih MainTab.TWEAK. Saat user sedang berada di
    // Game Profile/Root Monitor/App Manager, MainTab.TWEAK tetap aktif sehingga
    // klik Dashboard sebelumnya tidak mengubah apa pun. Request counter dari
    // MainScreen membuat event klik tetap terdeteksi walaupun index tab sama.
    LaunchedEffect(dashboardRequest) {
        if (dashboardRequest > 0) {
            selectedSubTab = TweakSubTab.DASHBOARD
            if (drawerState.isOpen) {
                drawerState.close()
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDetectedGames()
                dashboardViewModel.refreshDeviceInfo()
                viewModel.retryResolveUserIdIfMissing()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Pesan gagal/berhasil tampil sebagai banner kaca di atas layar, lalu hilang sendiri.
    var bannerText by remember { mutableStateOf("") }
    var bannerVisible by remember { mutableStateOf(false) }
    LaunchedEffect(state.message) {
        state.message?.let {
            bannerText = it
            bannerVisible = true
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(bannerVisible, bannerText) {
        if (bannerVisible) {
            delay(3_600L)
            bannerVisible = false
        }
    }

    val homeRoute = remember(startRoute) { TweakSubTab.valueOf(startRoute) }
    BackHandler(enabled = drawerState.isOpen || selectedSubTab != homeRoute) {
        if (drawerState.isOpen) coroutineScope.launch { drawerState.close() } else selectedSubTab = homeRoute
    }

    LaunchedEffect(selectedSubTab) {
        if (selectedSubTab == TweakSubTab.DASHBOARD) {
            while (true) {
                dashboardViewModel.refreshDeviceInfo()
                delay(12_000L)
            }
        }
    }

    LaunchedEffect(privilegeStatus.rootGranted) {
        val shouldReset = selectedSubTab.needsRoot && !privilegeStatus.rootGranted
        if (shouldReset) {
            selectedSubTab = TweakSubTab.DASHBOARD
            if (drawerState.isOpen) drawerState.close()
        }
    }

    val reduceMotion = LocalReduceMotionEnabled.current
    val drawerOpening = drawerState.targetValue == DrawerValue.Open
    val drawerProgress by animateFloatAsState(
        targetValue = if (drawerOpening && !reduceMotion) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
        label = "drawerPush",
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                drawerShape = RoundedCornerShape(topEnd = 32.dp, bottomEnd = 32.dp),
                drawerContainerColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxHeight().widthIn(max = 320.dp),
            ) {
                TweakDrawerContent(
                    selected = selectedSubTab,
                    rootGranted = privilegeStatus.rootGranted,
                    onlineUserCount = onlineUserCount,
                    isOpen = drawerOpening,
                    onSelect = { tab ->
                        selectedSubTab = tab
                        coroutineScope.launch { drawerState.close() }
                    },
                )
            }
        },
    ) {
        Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // Halaman mundur sedikit saat drawer terbuka.
                .graphicsLayer {
                    val scale = 1f - 0.05f * drawerProgress
                    scaleX = scale
                    scaleY = scale
                    translationX = 28.dp.toPx() * drawerProgress
                }
                .padding(contentPadding.withoutBottom())
                // Terminal Root must resize above the software keyboard so the
                // command field and run button remain visible while typing.
                .then(if (selectedSubTab == TweakSubTab.TERMINAL) Modifier.imePadding() else Modifier),
        ) {
            TweakHeader(
                title = if (selectedSubTab == TweakSubTab.DASHBOARD) stringResource(R.string.app_name) else stringResource(selectedSubTab.label),
                showLogo = selectedSubTab == TweakSubTab.DASHBOARD,
                userId = state.userId,
                isMembershipActive = state.isMembershipActive,
                onRetryUserId = viewModel::retryResolveUserIdIfMissing,
                onMenuClick = { coroutineScope.launch { drawerState.open() } },
                showPowerButton = privilegeStatus.rootGranted,
                onPowerClick = { selectedSubTab = TweakSubTab.POWER },
            )
            AnimatedContent(
                targetState = selectedSubTab,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    if (reduceMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        // Maju dari kanan, kembali dari kiri sesuai urutan menu.
                        val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                        (fadeIn(tween(260, delayMillis = 50)) +
                            slideInHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { direction * it / 7 } +
                            scaleIn(tween(300), initialScale = 0.97f)) togetherWith
                            (fadeOut(tween(130)) + slideOutHorizontally(tween(220)) { -direction * it / 12 })
                    }
                },
                label = "tweakRoute",
            ) { route ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (route.ownsScroll) Modifier else Modifier.verticalScroll(rememberScrollState()))
                    // Tinggi navbar ditaruh sebagai padding bawah DI DALAM area scroll,
                    // jadi konten bisa tembus ke belakang navbar tanpa strip kosong.
                    .padding(
                        // Profil game mengatur jarak tepinya sendiri supaya tidak dobel.
                        start = if (route == TweakSubTab.GAME_PROFILE) 0.dp else Spacing.screen,
                        end = if (route == TweakSubTab.GAME_PROFILE) 0.dp else Spacing.screen,
                        top = Spacing.sm,
                        // Dashboard: the grid has its own bottom contentPadding, so no outer
                        // padding here — otherwise the grid is cut flat above the navbar.
                        bottom = if (route == TweakSubTab.DASHBOARD || route == TweakSubTab.GAME_PROFILE) 0.dp
                        else Spacing.lg + contentPadding.calculateBottomPadding(),
                    ),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                if (route == TweakSubTab.DASHBOARD) {
                    KernelStyleDashboard(
                        info = dashboardState.deviceInfo,
                        rootGranted = privilegeStatus.rootGranted,
                        recentGames = dashboardState.recentPlayedGames,
                        onGameClick = dashboardViewModel::onGameClick,
                        onOpenTweaks = { selectedSubTab = TweakSubTab.TWEAK },
                        onOpenProfiles = { selectedSubTab = TweakSubTab.GAME_PROFILE },
                        onOpenHealth = { selectedSubTab = TweakSubTab.DEVICE_HEALTH },
                        onOpenMonitor = { selectedSubTab = TweakSubTab.GAME_MONITOR },
                        onOpenKernelManager = { selectedSubTab = TweakSubTab.KERNEL_MANAGER },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        bottomPadding = contentPadding.calculateBottomPadding() + 88.dp,
                        resetKey = dashboardRequest,
                    )
                    return@Column
                }

                if (route == TweakSubTab.BOOT_AUTOMATION) {
                    BootAutomationScreen()
                    return@Column
                }

                if (route == TweakSubTab.CHARGE_CONTROL) {
                    ChargeControlScreen()
                    return@Column
                }

                if (route == TweakSubTab.ROOT_MODULES) {
                    RootModulesScreen(onOpenPower = { selectedSubTab = TweakSubTab.POWER })
                    return@Column
                }

                if (route == TweakSubTab.DEVICE_HEALTH) {
                    DeviceHealthScreen()
                    return@Column
                }

                if (route == TweakSubTab.V310_CENTER) {
                    V310ControlCenterScreen(
                        onOpenMonitor = { selectedSubTab = TweakSubTab.ROOT_MONITOR },
                    )
                    return@Column
                }

                if (route == TweakSubTab.GAME_LIBRARY) {
                    GameLibraryScreen(
                        modifier = Modifier.fillMaxSize(),
                        onConfigureGame = { packageName ->
                            gameProfileViewModel.selectGame(packageName)
                            selectedSubTab = TweakSubTab.GAME_PROFILE
                        },
                    )
                    return@Column
                }

                if (route == TweakSubTab.GAME_MONITOR) {
                    GameMonitorScreen(
                        rootGranted = privilegeStatus.rootGranted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                    return@Column
                }

                if (route == TweakSubTab.GAME_PROFILE) {
                    GameProfileScreen(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        bottomPadding = contentPadding.calculateBottomPadding(),
                    )
                    return@Column
                }

                if (route == TweakSubTab.KERNEL_MANAGER) {

                    KernelManagerSection()
                    return@Column
                }

                if (route == TweakSubTab.ROOT_MONITOR) {

                    RootMonitorSection()
                    return@Column
                }

                if (route == TweakSubTab.APP_MANAGER) {

                    AppManagerScreen(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                    return@Column
                }

                if (route == TweakSubTab.BUILD_PROP) {

                    BuildPropScreen(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                    return@Column
                }

                if (route == TweakSubTab.POWER) {
                    PowerMenuScreen()
                    return@Column
                }

                if (route == TweakSubTab.KERNEL_TOOLS) {
                    KernelToolsSection()
                    return@Column
                }

                if (route == TweakSubTab.TERMINAL) {
                    TerminalScreen(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                    return@Column
                }

                Box(Modifier.cardEnterAnimation(0)) {
                    TweakOverviewCard(
                        rootGranted = privilegeStatus.rootGranted,
                        activeCount = state.activeTweakCount,
                        totalCount = if (privilegeStatus.rootGranted) TOTAL_TWEAKS else BASIC_TWEAKS,
                    )
                }

                // Alat pembersih diletakkan setelah ringkasan, sebelum kontrol
                // agar alur layar dimulai dari status lalu tindakan yang umum.
                Box(Modifier.cardEnterAnimation(1)) { RamCleanerCard() }

                SectionCard(title = stringResource(R.string.tweak_section_touch), modifier = Modifier.cardEnterAnimation(2), watermarkIcon = RemixIcons.TouchApp) {

                    TweakSlider(
                        label = stringResource(R.string.tweak_pointer_speed),
                        description = stringResource(R.string.tweak_pointer_speed_desc),
                        valueText = state.pointerSpeed.toString(),
                        value = state.pointerSpeed.toFloat(),
                        range = -7f..7f,
                        steps = 13,
                        onValueChange = viewModel::onPointerSpeedChange,
                        onValueChangeFinished = { viewModel.onPointerSpeedChangeFinished(activity) },
                    )
                    TweakSwitch(
                        label = stringResource(R.string.tweak_touch_boost),
                        description = stringResource(R.string.tweak_touch_boost_desc),
                        checked = state.touchBoost,
                        onCheckedChange = { checked -> viewModel.onTouchBoostChange(checked, activity) },
                        icon = RemixIcons.TouchApp,
                    )
                }

                SectionCard(title = stringResource(R.string.tweak_section_display_game), modifier = Modifier.cardEnterAnimation(3), watermarkIcon = RemixIcons.Monitor) {
                    TweakSwitch(
                        label = stringResource(R.string.tweak_force_refresh),
                        description = stringResource(R.string.tweak_force_refresh_desc) + " (${state.displayInfo.maxRefreshRate.toInt()}Hz)",
                        checked = state.forceMaxRefreshRate,
                        onCheckedChange = { checked -> viewModel.onForceRefreshChange(checked, activity) },
                        icon = RemixIcons.Bolt,
                    )
                    TweakSwitch(
                        label = stringResource(R.string.tweak_rotation_lock),
                        description = stringResource(R.string.tweak_rotation_lock_desc),
                        checked = state.rotationLockEnabled,
                        onCheckedChange = { checked -> viewModel.onRotationLockChange(checked, activity) },
                        icon = RemixIcons.RestartAlt,
                    )
                    TweakSwitch(
                        label = stringResource(R.string.tweak_game_mode),
                        description = stringResource(R.string.tweak_game_mode_desc),
                        checked = state.gameModeEnabled,
                        onCheckedChange = { checked -> viewModel.onGameModeChange(checked, activity) },
                        icon = RemixIcons.NotificationsOff,
                    )
                }

                if (privilegeStatus.rootGranted) {
                    SectionCard(title = stringResource(R.string.tweak_section_root_cpu), modifier = Modifier.cardEnterAnimation(4), watermarkIcon = RemixIcons.Memory) {
                        TweakDropdown(
                            label = stringResource(R.string.tweak_cpu_governor),
                            description = stringResource(R.string.tweak_cpu_governor_desc),
                            options = listOf(
                                CpuGovernor.SCHEDUTIL,
                                CpuGovernor.PERFORMANCE,
                                CpuGovernor.ONDEMAND,
                                CpuGovernor.POWERSAVE,
                                CpuGovernor.UNIVERSAL,
                            ),
                            selected = state.cpuGovernor,
                            optionLabel = { governor -> cpuGovernorLabel(governor) },
                            onOptionSelected = { governor -> viewModel.onCpuGovernorChange(governor, activity) },
                            icon = RemixIcons.Speed,
                        )
                        TweakSwitch(
                            label = stringResource(R.string.tweak_ram_priority),
                            description = stringResource(R.string.tweak_ram_priority_desc),
                            checked = state.ramPriorityMode,
                            onCheckedChange = { checked -> viewModel.onRamPriorityModeChange(checked, activity) },
                            icon = RemixIcons.Memory,
                        )
                        TweakSwitch(
                            label = stringResource(R.string.tweak_gpu_performance),
                            description = stringResource(R.string.tweak_gpu_performance_desc),
                            checked = state.gpuPerformanceMode,
                            onCheckedChange = { checked -> viewModel.onGpuPerformanceModeChange(checked, activity) },
                            icon = RemixIcons.DeveloperBoard,
                        )
                        TweakSwitch(
                            label = stringResource(R.string.tweak_thermal_throttle),
                            description = stringResource(R.string.tweak_thermal_throttle_desc),
                            checked = state.thermalThrottleOverride,
                            onCheckedChange = { checked -> viewModel.onThermalThrottleOverrideChange(checked, activity) },
                            icon = RemixIcons.Thermostat,
                        )
                    }

                    SectionCard(title = stringResource(R.string.tweak_section_root_system), modifier = Modifier.cardEnterAnimation(5), watermarkIcon = RemixIcons.Terminal) {
                        TweakSwitch(
                            label = stringResource(R.string.tweak_io_scheduler_boost),
                            description = stringResource(R.string.tweak_io_scheduler_boost_desc),
                            checked = state.ioSchedulerBoost,
                            onCheckedChange = { checked -> viewModel.onIoSchedulerBoostChange(checked, activity) },
                            icon = RemixIcons.SdStorage,
                        )
                        TweakSwitch(
                            label = stringResource(R.string.tweak_vm_heap_boost),
                            description = stringResource(R.string.tweak_vm_heap_boost_desc),
                            checked = state.vmHeapBoost,
                            onCheckedChange = { checked -> viewModel.onVmHeapBoostChange(checked, activity) },
                            icon = RemixIcons.Memory,
                        )

                        TweakSwitch(
                            label = stringResource(R.string.tweak_doze_disabled),
                            description = stringResource(R.string.tweak_doze_disabled_desc),
                            checked = state.dozeDisabled,
                            onCheckedChange = { checked -> viewModel.onDozeDisabledChange(checked, activity) },
                            icon = RemixIcons.BatteryChargingFull,
                        )
                        TweakSwitch(
                            label = stringResource(R.string.tweak_kill_background_apps),
                            description = stringResource(R.string.tweak_kill_background_apps_desc),
                            checked = state.killBackgroundApps,
                            onCheckedChange = { checked -> viewModel.onKillBackgroundAppsChange(checked, activity) },
                            icon = RemixIcons.CleaningServices,
                        )
                    }
                }

                LiquidOutlinedButton(
                    onClick = { viewModel.resetTweaks(activity) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.tweak_reset),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            }
        }
        TweakMessageBanner(
            text = bannerText,
            visible = bannerVisible,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = contentPadding.calculateTopPadding() + Spacing.sm, start = Spacing.lg, end = Spacing.lg),
        )
        }
    }
}

@Composable
private fun cpuGovernorLabel(governor: CpuGovernor): String = when (governor) {
    CpuGovernor.SCHEDUTIL -> stringResource(R.string.tweak_cpu_governor_schedutil)
    CpuGovernor.PERFORMANCE -> stringResource(R.string.tweak_cpu_governor_performance)
    CpuGovernor.ONDEMAND -> stringResource(R.string.tweak_cpu_governor_ondemand)
    CpuGovernor.POWERSAVE -> stringResource(R.string.tweak_cpu_governor_battery)
    CpuGovernor.UNIVERSAL -> stringResource(R.string.tweak_cpu_governor_universal)
}

/** Jumlah tweak tersimpan yang sedang aktif. */
private val TweakUiState.activeTweakCount: Int
    get() = listOf(
        pointerSpeed != 0, touchBoost, forceMaxRefreshRate, rotationLockEnabled, gameModeEnabled,
        cpuGovernor != CpuGovernor.UNIVERSAL, ramPriorityMode, thermalThrottleOverride,
        gpuPerformanceMode, ioSchedulerBoost, vmHeapBoost, dozeDisabled,
    ).count { it }

private const val TOTAL_TWEAKS = 12
private const val BASIC_TWEAKS = 5

@Composable
private fun TweakOverviewCard(rootGranted: Boolean, activeCount: Int, totalCount: Int) {
    val palette = LocalAetherPalette.current
    val colors = MaterialTheme.colorScheme
    val progress by animateFloatAsState(
        targetValue = (activeCount / totalCount.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
        label = "tweakProgress",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(Brush.linearGradient(listOf(palette.accentContainer, palette.surface)))
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(
            modifier = Modifier.size(78.dp).drawBehind {
                val stroke = Stroke(8.dp.toPx(), cap = StrokeCap.Round)
                val inset = stroke.width / 2
                val arc = Size(size.width - stroke.width, size.height - stroke.width)
                drawArc(palette.accent.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), arc, style = stroke)
                if (progress > 0.005f) drawArc(palette.accent, -90f, 360f * progress, false, Offset(inset, inset), arc, style = stroke)
            },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = activeCount,
                transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically { if (up) it else -it } + fadeIn()) togetherWith
                        (slideOutVertically { if (up) -it else it } + fadeOut())
                },
                label = "tweakCount",
            ) { count ->
                Text("$count", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = colors.onSurface)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.tweak_active_summary, activeCount, totalCount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
            )
            Text(
                text = str(
                    if (rootGranted) R.string.tweak_kontrol_kernel_yang_didukung_perangkat
                    else R.string.tweak_kontrol_sistem_tertentu_memerlukan_akses,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            StatusPill(
                text = str(if (rootGranted) R.string.tweak_root_aktif else R.string.tweak_tanpa_root),
                containerColor = palette.bg.copy(alpha = 0.55f),
                contentColor = colors.onSurface,
                dotColor = if (rootGranted) palette.accent else palette.warning,
            )
        }
    }
}

@Composable
private fun TweakMessageBanner(text: String, visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(spring(0.7f, Spring.StiffnessMediumLow)) { -it * 2 } + fadeIn() + scaleIn(initialScale = 0.9f),
        exit = slideOutVertically(tween(220)) { -it * 2 } + fadeOut(tween(180)),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shadowElevation = 8.dp,
        ) {
            Row(
                Modifier.padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(RemixIcons.Info, null, Modifier.size(20.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun TweakHeader(
    title: String,
    showLogo: Boolean,
    userId: String?,
    isMembershipActive: Boolean,
    onRetryUserId: () -> Unit,
    onMenuClick: () -> Unit,
    showPowerButton: Boolean,
    onPowerClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderButton(RemixIcons.Menu, stringResource(R.string.tweak_menu_open_cd), onMenuClick)
        AnimatedContent(
            targetState = title to showLogo,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                (slideInVertically { it / 2 } + fadeIn(tween(220))) togetherWith
                    (slideOutVertically { -it / 2 } + fadeOut(tween(140)))
            },
            label = "tweakTitle",
        ) { (text, logo) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (logo) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_aetherx_logo),
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        StatusPill(
            text = if (userId != null) stringResource(R.string.tweak_user_id_format, userId) else stringResource(R.string.tweak_user_id_pending),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = if (userId != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            leadingIcon = if (isMembershipActive && userId != null) RemixIcons.WorkspacePremium else null,
            modifier = Modifier.clip(CircleShape).clickable(enabled = userId == null, onClick = onRetryUserId),
        )
        if (showPowerButton) {
            HeaderButton(RemixIcons.PowerSettingsNew, stringResource(R.string.nav_power_menu), onPowerClick)
        }
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val source = rememberPressScaleInteractionSource()
    Box(
        modifier = Modifier
            .pressScale(source, 0.88f)
            .size(44.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
    }
}
