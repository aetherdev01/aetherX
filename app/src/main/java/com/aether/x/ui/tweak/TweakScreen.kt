package com.aether.x.ui.tweak

import com.aether.x.ui.components.RootLockHost
import com.aether.x.ui.components.RootLockBanner
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.data.AnimationSpeed
import com.aether.x.data.CpuGovernor
import com.aether.x.data.ExtraTweak
import com.aether.x.ui.appmanager.AppManagerScreen
import com.aether.x.ui.components.ChoiceItem
import com.aether.x.ui.components.GaugeRing
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.LiquidPillOption
import com.aether.x.ui.components.LiquidPillTabs
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.PageEdge
import com.aether.x.ui.components.RollingText
import com.aether.x.ui.components.StatusPill
import com.aether.x.ui.components.SwitchItem
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.heroSurface
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.components.screenEnter
import com.aether.x.ui.components.screenExit
import com.aether.x.ui.components.slideSpring
import com.aether.x.ui.components.unlockItem
import com.aether.x.ui.components.withoutBottom
import com.aether.x.ui.dashboard.DashboardViewModel
import com.aether.x.ui.dashboard.KernelStyleDashboard
import com.aether.x.ui.dashboard.RamCleanerCard
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.monitor.GameMonitorScreen
import com.aether.x.ui.monitor.RootMonitorSection
import com.aether.x.ui.theme.LocalAetherPalette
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
            // Angka yang berubah terus dibaca kartu monitor sendiri; info perangkat cukup sekali per kunjungan.
            dashboardViewModel.refreshDeviceInfo()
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
                showPowerButton = true,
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
                        screenEnter(direction, false) togetherWith screenExit(direction, false)
                    }
                },
                label = "tweakRoute",
            ) { route ->
            val locked = !privilegeStatus.rootGranted
            RootLockHost(locked) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (route.ownsScroll) Modifier else Modifier.verticalScroll(rememberScrollState()))
                    // Tinggi navbar ditaruh sebagai padding bawah DI DALAM area scroll,
                    // jadi konten bisa tembus ke belakang navbar tanpa strip kosong.
                    .padding(
                        start = route.edgePadding,
                        end = route.edgePadding,
                        top = Spacing.sm,
                        // Dashboard: the grid has its own bottom contentPadding, so no outer
                        // padding here — otherwise the grid is cut flat above the navbar.
                        bottom = if (route == TweakSubTab.DASHBOARD || route in SELF_PADDED_ROUTES) 0.dp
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

                if (locked && (route.needsRoot || route == TweakSubTab.TWEAK)) {
                    if (route.isReadThroughRoot) {
                        Column(
                            if (!route.ownsScroll) Modifier
                            else Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = Spacing.lg + contentPadding.calculateBottomPadding()),
                            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                        ) {
                            RootLockBanner()
                            LockedFeaturePage(route)
                        }
                        return@Column
                    }
                    RootLockBanner()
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
                        bottomPadding = contentPadding.calculateBottomPadding(),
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
                        bottomPadding = contentPadding.calculateBottomPadding(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                    return@Column
                }

                if (route == TweakSubTab.BUILD_PROP) {

                    BuildPropScreen(
                        bottomPadding = contentPadding.calculateBottomPadding(),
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

                TweakOverview(
                    rootGranted = privilegeStatus.rootGranted,
                    activeCount = if (locked) 0 else state.activeTweakCount,
                    totalCount = TOTAL_TWEAKS,
                )
                TweakCategories(
                    state = state,
                    viewModel = viewModel,
                    activity = activity,
                )
                RamCleanerCard(enterIndex = 3)

                LiquidOutlinedButton(
                    onClick = { viewModel.resetTweaks(activity) },
                    enabled = !locked,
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
        touchBoost, forceMaxRefreshRate, gameModeEnabled,
        cpuGovernor != CpuGovernor.UNIVERSAL, ramPriorityMode, thermalThrottleOverride,
        gpuPerformanceMode, ioSchedulerBoost, vmHeapBoost, dozeDisabled, animationSpeed != AnimationSpeed.DEFAULT,
    ).count { it } + extraTweaks.size

private const val BASIC_TWEAKS = 4
private val TOTAL_TWEAKS = BASIC_TWEAKS + 7 + ExtraTweak.entries.size

private class ExtraRow(val tweak: ExtraTweak, @param:StringRes val label: Int, @param:StringRes val description: Int, val icon: ImageVector)

private val PERFORMANCE_EXTRAS = listOf(
    ExtraRow(ExtraTweak.APP_BOOST, R.string.tweak_app_boost, R.string.tweak_app_boost_desc, RemixIcons.RocketLaunch),
    ExtraRow(ExtraTweak.BACKGROUND_CORES, R.string.tweak_background_cores, R.string.tweak_background_cores_desc, RemixIcons.Apps),
    ExtraRow(ExtraTweak.LIGHT_STORAGE, R.string.tweak_light_storage, R.string.tweak_light_storage_desc, RemixIcons.SdStorage),
    ExtraRow(ExtraTweak.PHANTOM_PROCESS, R.string.tweak_phantom, R.string.tweak_phantom_desc, RemixIcons.Terminal),
    ExtraRow(ExtraTweak.READ_AHEAD, R.string.tweak_read_ahead, R.string.tweak_read_ahead_desc, RemixIcons.SportsEsports),
    ExtraRow(ExtraTweak.APP_FREEZER, R.string.tweak_freezer, R.string.tweak_freezer_desc, RemixIcons.Block),
    ExtraRow(ExtraTweak.NO_BLUR, R.string.tweak_no_blur, R.string.tweak_no_blur_desc, RemixIcons.VisibilityOff),
)

private val NETWORK_EXTRAS = listOf(
    ExtraRow(ExtraTweak.NETWORK, R.string.tweak_network, R.string.tweak_network_desc, RemixIcons.NetworkCheck),
    ExtraRow(ExtraTweak.WIFI_SCAN, R.string.tweak_wifi_scan, R.string.tweak_wifi_scan_desc, RemixIcons.BatteryFull),
    ExtraRow(ExtraTweak.TCP_BBR, R.string.tweak_bbr, R.string.tweak_bbr_desc, RemixIcons.Speed),
    ExtraRow(ExtraTweak.MOBILE_DATA_IDLE, R.string.tweak_mobile_idle, R.string.tweak_mobile_idle_desc, RemixIcons.PhoneAndroid),
)

private enum class TweakCategory(@param:StringRes val label: Int) {
    DISPLAY(R.string.tweak_tab_display),
    CPU(R.string.tweak_tab_cpu),
    SYSTEM(R.string.tweak_tab_system),
    NETWORK(R.string.tweak_tab_network),
}

private val TweakUiState.displayActive: Int
    get() = listOf(touchBoost, forceMaxRefreshRate, gameModeEnabled, animationSpeed != AnimationSpeed.DEFAULT).count { it }
private val TweakUiState.cpuActive: Int
    get() = listOf(cpuGovernor != CpuGovernor.UNIVERSAL, ramPriorityMode, gpuPerformanceMode, thermalThrottleOverride).count { it }
private val TweakUiState.systemActive: Int
    get() = listOf(ioSchedulerBoost, vmHeapBoost, dozeDisabled).count { it }

/** Satu kategori tampil dalam satu waktu: daftar lebih pendek, dan yang disusun saat masuk layar lebih sedikit. */
@Composable
private fun TweakCategories(state: TweakUiState, viewModel: TweakViewModel, activity: Activity?) {
    var categoryName by rememberSaveable { mutableStateOf(TweakCategory.DISPLAY.name) }
    val category = TweakCategory.valueOf(categoryName)
    val reduceMotion = LocalReduceMotionEnabled.current
    LiquidPillTabs(
        options = TweakCategory.entries.map { LiquidPillOption(str(it.label)) },
        selectedIndex = category.ordinal,
        onSelect = { categoryName = TweakCategory.entries[it].name },
        modifier = Modifier.cardEnterAnimation(1),
    )
    AnimatedContent(
        targetState = category,
        modifier = Modifier.fillMaxWidth().cardEnterAnimation(2),
        transitionSpec = {
            val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
            if (reduceMotion) fadeIn(tween(70)) togetherWith fadeOut(tween(60)) using null
            else (slideInHorizontally(slideSpring(0.86f, 380f)) { direction * it / 3 } + fadeIn(tween(220, delayMillis = 40))) togetherWith
                (slideOutHorizontally(tween(200)) { -direction * it / 4 } + fadeOut(tween(130))) using
                SizeTransform(clip = false) { _, _ -> spring(1f, 420f) }
        },
        label = "tweakCategory",
    ) { shown ->
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            when (shown) {
                TweakCategory.DISPLAY -> DisplayTweaks(state, viewModel, activity, enterIndex = -1)
                TweakCategory.CPU -> {
                    Group(title = str(R.string.tweak_section_root_cpu), trailing = str(R.string.tweak_active_count, state.cpuActive), enterIndex = -1) {
                        ChoiceItem(
                            label = str(R.string.tweak_cpu_governor),
                            description = str(R.string.tweak_cpu_governor_desc),
                            options = listOf(
                                CpuGovernor.SCHEDUTIL,
                                CpuGovernor.PERFORMANCE,
                                CpuGovernor.ONDEMAND,
                                CpuGovernor.POWERSAVE,
                                CpuGovernor.UNIVERSAL,
                            ),
                            selected = state.cpuGovernor,
                            optionLabel = { cpuGovernorLabel(it) },
                            onSelect = { viewModel.onCpuGovernorChange(it, activity) },
                            icon = RemixIcons.Speed,
                        )
                        SwitchItem(
                            label = str(R.string.tweak_ram_priority),
                            description = str(R.string.tweak_ram_priority_desc),
                            checked = state.ramPriorityMode,
                            onCheckedChange = { viewModel.onRamPriorityModeChange(it, activity) },
                            icon = RemixIcons.Memory,
                        )
                        SwitchItem(
                            label = str(R.string.tweak_gpu_performance),
                            description = str(R.string.tweak_gpu_performance_desc),
                            checked = state.gpuPerformanceMode,
                            onCheckedChange = { viewModel.onGpuPerformanceModeChange(it, activity) },
                            icon = RemixIcons.DeveloperBoard,
                        )
                        SwitchItem(
                            label = str(R.string.tweak_thermal_throttle),
                            description = str(R.string.tweak_thermal_throttle_desc),
                            checked = state.thermalThrottleOverride,
                            onCheckedChange = { viewModel.onThermalThrottleOverrideChange(it, activity) },
                            icon = RemixIcons.Thermostat,
                        )
                    }
                }
                TweakCategory.SYSTEM -> {
                    Group(title = str(R.string.tweak_section_root_system), trailing = str(R.string.tweak_active_count, state.systemActive), enterIndex = -1) {
                        SwitchItem(
                            label = str(R.string.tweak_io_scheduler_boost),
                            description = str(R.string.tweak_io_scheduler_boost_desc),
                            checked = state.ioSchedulerBoost,
                            onCheckedChange = { viewModel.onIoSchedulerBoostChange(it, activity) },
                            icon = RemixIcons.SdStorage,
                        )
                        SwitchItem(
                            label = str(R.string.tweak_vm_heap_boost),
                            description = str(R.string.tweak_vm_heap_boost_desc),
                            checked = state.vmHeapBoost,
                            onCheckedChange = { viewModel.onVmHeapBoostChange(it, activity) },
                            icon = RemixIcons.Layers,
                        )
                        SwitchItem(
                            label = str(R.string.tweak_doze_disabled),
                            description = str(R.string.tweak_doze_disabled_desc),
                            checked = state.dozeDisabled,
                            onCheckedChange = { viewModel.onDozeDisabledChange(it, activity) },
                            icon = RemixIcons.BatteryChargingFull,
                        )
                    }
                    ExtraTweakGroup(R.string.tweak_section_smooth, PERFORMANCE_EXTRAS, state.extraTweaks) { tweak, on, label ->
                        viewModel.onExtraTweakChange(tweak, on, label, activity)
                    }
                }
                TweakCategory.NETWORK ->
                    ExtraTweakGroup(R.string.tweak_section_network, NETWORK_EXTRAS, state.extraTweaks) { tweak, on, label ->
                        viewModel.onExtraTweakChange(tweak, on, label, activity)
                    }
            }
        }
    }
}

@Composable
private fun DisplayTweaks(state: TweakUiState, viewModel: TweakViewModel, activity: Activity?, enterIndex: Int) {
    Group(title = str(R.string.tweak_section_display_game), trailing = str(R.string.tweak_active_count, state.displayActive), enterIndex = enterIndex) {
        SwitchItem(
            label = str(R.string.tweak_touch_boost),
            description = str(R.string.tweak_touch_boost_desc),
            checked = state.touchBoost,
            onCheckedChange = { viewModel.onTouchBoostChange(it, activity) },
            icon = RemixIcons.TouchApp,
        )
        SwitchItem(
            label = str(R.string.tweak_force_refresh),
            description = str(R.string.tweak_force_refresh_desc) + " (${state.displayInfo.maxRefreshRate.toInt()}Hz)",
            checked = state.forceMaxRefreshRate,
            onCheckedChange = { viewModel.onForceRefreshChange(it, activity) },
            icon = RemixIcons.Bolt,
        )
        SwitchItem(
            label = str(R.string.tweak_game_mode),
            description = str(R.string.tweak_game_mode_desc),
            checked = state.gameModeEnabled,
            onCheckedChange = { viewModel.onGameModeChange(it, activity) },
            icon = RemixIcons.NotificationsOff,
        )
        val animationLabel = str(R.string.tweak_animation_speed)
        ChoiceItem(
            label = animationLabel,
            description = str(R.string.tweak_animation_speed_desc),
            options = AnimationSpeed.entries,
            selected = state.animationSpeed,
            optionLabel = { animationSpeedLabel(it) },
            onSelect = { viewModel.onAnimationSpeedChange(it, animationLabel, activity) },
            icon = RemixIcons.PlayArrow,
        )
    }
}

@Composable
private fun ExtraTweakGroup(
    @StringRes title: Int,
    rows: List<ExtraRow>,
    active: Set<ExtraTweak>,
    onChange: (ExtraTweak, Boolean, String) -> Unit,
) {
    Group(title = str(title), trailing = str(R.string.tweak_active_count, rows.count { it.tweak in active }), enterIndex = -1) {
        rows.forEach { row ->
            val label = str(row.label)
            SwitchItem(
                label = label,
                description = str(row.description),
                checked = row.tweak in active,
                onCheckedChange = { onChange(row.tweak, it, label) },
                icon = row.icon,
            )
        }
    }
}

@Composable
private fun animationSpeedLabel(speed: AnimationSpeed): String = when (speed) {
    AnimationSpeed.DEFAULT -> str(R.string.tweak_animation_default)
    AnimationSpeed.FAST -> "0.5x"
    AnimationSpeed.FASTER -> "0.25x"
    AnimationSpeed.OFF -> str(R.string.tweak_animation_off)
}

/** Halaman dengan daftar berkelompok memakai tepi tipis; halaman lain tetap seperti semula. */
private val GROUPED_ROUTES = setOf(
    TweakSubTab.TWEAK, TweakSubTab.V310_CENTER, TweakSubTab.KERNEL_MANAGER, TweakSubTab.ROOT_MONITOR,
    TweakSubTab.KERNEL_TOOLS, TweakSubTab.GAME_MONITOR, TweakSubTab.APP_MANAGER, TweakSubTab.BUILD_PROP,
    TweakSubTab.ROOT_MODULES, TweakSubTab.POWER,
)

/** Halaman yang menaruh tinggi navbar di dalam daftarnya sendiri. */
private val SELF_PADDED_ROUTES = setOf(
    TweakSubTab.GAME_PROFILE, TweakSubTab.GAME_MONITOR, TweakSubTab.APP_MANAGER, TweakSubTab.BUILD_PROP,
)

private val TweakSubTab.edgePadding: Dp
    get() = when (this) {
        // Profil game mengatur jarak tepinya sendiri supaya tidak dobel.
        TweakSubTab.GAME_PROFILE -> 0.dp
        in GROUPED_ROUTES -> PageEdge
        else -> Spacing.screen
    }

@Composable
private fun TweakOverview(rootGranted: Boolean, activeCount: Int, totalCount: Int) {
    val palette = LocalAetherPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().cardEnterAnimation(0).heroSurface().padding(22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        GaugeRing(activeCount / totalCount.toFloat()) {
            RollingText(
                "$activeCount",
                MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                palette.textPrimary,
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = str(R.string.tweak_active_summary, activeCount, totalCount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Text(
                text = str(
                    if (rootGranted) R.string.tweak_kontrol_kernel_yang_didukung_perangkat
                    else R.string.tweak_kontrol_sistem_tertentu_memerlukan_akses,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
            StatusPill(
                text = str(if (rootGranted) R.string.tweak_root_aktif else R.string.tweak_tanpa_root),
                containerColor = palette.bg.copy(alpha = 0.55f),
                contentColor = palette.textPrimary,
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
        enter = slideInVertically(slideSpring(0.7f, Spring.StiffnessMediumLow)) { -it * 2 } + fadeIn() + scaleIn(initialScale = 0.9f),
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
        modifier = Modifier.unlockItem(0).fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.md),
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
