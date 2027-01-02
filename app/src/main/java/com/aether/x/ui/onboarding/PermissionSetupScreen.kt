package com.aether.x.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.core.permission.RequestFailureReason
import com.aether.x.core.permission.RequestFeedback
import com.aether.x.data.AetherXPreferences
import com.aether.x.data.AppPreferences
import com.aether.x.ui.components.AdminContactItem
import com.aether.x.ui.components.AetherBackground
import com.aether.x.ui.components.ExpandReveal
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.NoteText
import com.aether.x.ui.components.PageEdge
import com.aether.x.ui.components.SwitchItem
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private const val PAGE_WELCOME = 0
private const val PAGE_ROOT = 1
private const val PAGE_SUPPORT = 2
private const val PAGE_FINISH = 3
private const val PAGE_COUNT = 4

/**
 * Izin AetherX. [stepByStep] true = onboarding empat halaman yang bisa digeser; false = satu
 * halaman ringkas untuk layar Kelola Akses. Root wajib: halaman setelah "Akses root" baru bisa
 * dibuka setelah root diizinkan.
 */
@Composable
fun PermissionSetupScreen(
    onContinue: () -> Unit,
    stepByStep: Boolean,
) {
    val context = LocalContext.current
    val status by PrivilegeManager.status.collectAsStateWithLifecycle()
    var feedbackText by remember { mutableStateOf<String?>(null) }
    val appPreferences = remember(context.applicationContext) { AetherXPreferences(context.applicationContext) }
    val savedPrefs by appPreferences.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val setupScope = rememberCoroutineScope()

    var ignoringBatteryOptimizations by remember {
        mutableStateOf(PrivilegeManager.isIgnoringBatteryOptimizations(context))
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        PrivilegeManager.refreshSupportingPermissions(context)
    }

    LaunchedEffect(Unit) {
        PrivilegeManager.refreshSupportingPermissions(context)
    }

    LaunchedEffect(Unit) {
        PrivilegeManager.events.collect { feedback ->
            feedbackText = when (feedback) {
                is RequestFeedback.Granted -> context.getString(R.string.permission_feedback_root_granted)
                is RequestFeedback.Failed -> when (feedback.reason) {
                    RequestFailureReason.ROOT_DENIED_OR_UNAVAILABLE ->
                        context.getString(R.string.permission_feedback_root_denied)
                    RequestFailureReason.ROOT_ALREADY_IN_PROGRESS ->
                        context.getString(R.string.permission_feedback_root_in_progress)
                }
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                PrivilegeManager.refreshSupportingPermissions(context)
                PrivilegeManager.refreshAll()
                ignoringBatteryOptimizations = PrivilegeManager.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val supportingGranted = listOf(
        status.writeSettingsGranted,
        status.overlayGranted,
        status.notificationsGranted,
    ).count { it }

    LaunchedEffect(feedbackText) {
        if (feedbackText != null) {
            delay(4_000)
            feedbackText = null
        }
    }

    val rootGroup: @Composable () -> Unit = {
        Group(enterIndex = 1) {
            PermissionItem(
                icon = RemixIcons.Shield,
                title = R.string.setup_page_access_title,
                description = R.string.setup_method_root_desc,
                granted = status.rootGranted,
                loading = status.checkingRoot,
                onRequest = { PrivilegeManager.requestRoot(context) },
            )
            ExpandReveal(feedbackText != null) {
                // Teks terakhir dipertahankan selama baris menutup supaya tidak kosong mendadak.
                var shown by remember { mutableStateOf("") }
                feedbackText?.let { shown = it }
                GroupItem {
                    Text(shown, style = MaterialTheme.typography.bodySmall, color = LocalAetherPalette.current.textPrimary)
                }
            }
            ExpandReveal(!status.rootGranted && !status.checkingRoot) {
                GroupItem(onClick = { PrivilegeManager.refreshAll() }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(RemixIcons.Refresh, null, tint = LocalAetherPalette.current.textSecondary, modifier = Modifier.size(24.dp))
                        Text(str(R.string.setup_verify_again), style = MaterialTheme.typography.titleSmall, color = LocalAetherPalette.current.textPrimary)
                    }
                }
            }
        }
    }
    val supportGroup: @Composable (Boolean) -> Unit = { titled ->
        Group(
            title = if (titled) str(R.string.setup_supporting_title) else null,
            trailing = "$supportingGranted/3",
            enterIndex = 2,
        ) {
            PermissionItem(
                icon = RemixIcons.Settings,
                title = R.string.setup_method_write_settings,
                description = R.string.setup_method_write_settings_desc,
                granted = status.writeSettingsGranted,
                onRequest = { PrivilegeManager.requestWriteSettings(context) },
            )
            PermissionItem(
                icon = RemixIcons.Layers,
                title = R.string.setup_method_overlay,
                description = R.string.setup_method_overlay_desc,
                granted = status.overlayGranted,
                onRequest = { PrivilegeManager.requestOverlayPermission(context) },
            )
            PermissionItem(
                icon = RemixIcons.NotificationsActive,
                title = R.string.setup_method_notifications,
                description = R.string.setup_method_notifications_desc,
                granted = status.notificationsGranted,
                onRequest = { notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) },
            )
        }
    }
    val extraGroup: @Composable (Boolean) -> Unit = { titled ->
        Group(title = if (titled) str(R.string.setup_extra_title) else null, enterIndex = 3) {
            PermissionItem(
                icon = RemixIcons.BatteryChargingFull,
                title = R.string.setup_battery_optimization_title,
                description = R.string.setup_battery_optimization_desc,
                granted = ignoringBatteryOptimizations,
                onRequest = { PrivilegeManager.requestIgnoreBatteryOptimizations(context) },
            )
            SwitchItem(
                label = str(R.string.setup_low_end_title),
                description = str(R.string.setup_low_end_desc),
                checked = savedPrefs.lowEndMode,
                onCheckedChange = { on -> setupScope.launch { appPreferences.setLowEndMode(on) } },
                icon = RemixIcons.Speed,
            )
        }
    }
    val note: @Composable () -> Unit = {
        AnimatedContent(status.rootGranted, label = "setupNote") { rooted ->
            NoteText(str(if (rooted) R.string.setup_safety_note else R.string.setup_limited_note))
        }
    }

    AetherBackground(modifier = Modifier.fillMaxSize()) {
        if (!stepByStep) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = PageEdge),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SetupHeading(R.string.setup_title, R.string.setup_subtitle, Modifier.padding(top = 24.dp))
                    rootGroup()
                    supportGroup(true)
                    extraGroup(true)
                    note()
                }
                SetupButton(R.string.permission_setup_kembali, onContinue)
            }
            return@AetherBackground
        }

        val pager = rememberPagerState { if (status.rootGranted) PAGE_COUNT else PAGE_ROOT + 1 }
        val goTo: (Int) -> Unit = { page -> setupScope.launch { pager.animateScrollToPage(page, animationSpec = spring(0.85f, 260f)) } }
        BackHandler(enabled = pager.currentPage > 0) { goTo(pager.currentPage - 1) }
        // Izin yang baru saja diberikan membawa ke halaman berikutnya, setelah centangnya sempat terlihat.
        AdvanceWhenGranted(status.rootGranted, pager, PAGE_ROOT, goTo)
        AdvanceWhenGranted(supportingGranted == 3, pager, PAGE_SUPPORT, goTo)

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                when (page) {
                    PAGE_WELCOME -> SetupPage(pager, page, null, R.string.setup_welcome_title, R.string.setup_welcome_subtitle) {}
                    PAGE_ROOT -> SetupPage(pager, page, RemixIcons.Shield, R.string.setup_root_title, R.string.setup_root_subtitle) {
                        rootGroup()
                        if (!status.rootGranted) Group(enterIndex = 2) { AdminContactItem() }
                    }
                    PAGE_SUPPORT -> SetupPage(pager, page, RemixIcons.Layers, R.string.setup_supporting_title, R.string.setup_support_subtitle) { supportGroup(false) }
                    else -> SetupPage(pager, page, RemixIcons.RocketLaunch, R.string.setup_finish_title, R.string.setup_finish_subtitle) {
                        extraGroup(false)
                        note()
                    }
                }
            }
            StepIndicator(pager, PAGE_COUNT)
            SetupButton(
                label = when (pager.targetPage) {
                    PAGE_WELCOME -> R.string.setup_start
                    PAGE_ROOT -> if (status.rootGranted) R.string.setup_next else R.string.setup_allow_root
                    PAGE_SUPPORT -> if (supportingGranted == 3) R.string.setup_next else R.string.setup_skip
                    else -> R.string.setup_open_app
                },
                onClick = {
                    when {
                        pager.currentPage >= PAGE_ROOT && !status.rootGranted -> PrivilegeManager.requestRoot(context)
                        pager.currentPage >= PAGE_FINISH -> onContinue()
                        else -> goTo(pager.currentPage + 1)
                    }
                },
            )
        }
    }
}

@Composable
private fun AdvanceWhenGranted(granted: Boolean, pager: PagerState, page: Int, goTo: (Int) -> Unit) {
    var before by remember { mutableStateOf(granted) }
    LaunchedEffect(granted) {
        val justGranted = granted && !before
        before = granted
        if (justGranted && pager.currentPage == page) {
            delay(900)
            if (pager.currentPage == page) goTo(page + 1)
        }
    }
}

/** Ikon besar bergerak lebih lambat daripada teksnya saat halaman digeser. */
@Composable
private fun SetupPage(
    pager: PagerState,
    page: Int,
    icon: ImageVector?,
    @StringRes title: Int,
    @StringRes subtitle: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val offset = { if (reduceMotion) 0f else pager.getOffsetDistanceInPages(page).coerceIn(-1f, 1f) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = PageEdge, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(if (icon == null) 176.dp else 104.dp)
                .graphicsLayer {
                    val o = offset()
                    val scale = 1f - 0.35f * o.absoluteValue
                    scaleX = scale
                    scaleY = scale
                    rotationZ = o * 18f
                    translationX = o * size.width
                    alpha = 1f - o.absoluteValue
                },
            contentAlignment = Alignment.Center,
        ) {
            if (icon == null) {
                Image(painterResource(R.drawable.logo), null, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(palette.accent))
            } else {
                Canvas(Modifier.fillMaxSize()) { drawCircle(palette.accentContainer) }
                Icon(icon, null, tint = palette.accent, modifier = Modifier.size(48.dp))
            }
        }
        SetupHeading(title, subtitle, Modifier.graphicsLayer { alpha = 1f - offset().absoluteValue }, centered = true)
        content()
    }
}

@Composable
private fun SetupHeading(@StringRes title: Int, @StringRes subtitle: Int, modifier: Modifier = Modifier, centered: Boolean = false) {
    val palette = LocalAetherPalette.current
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            str(title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = palette.textPrimary,
            textAlign = align,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            str(subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = align,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Titik aktif memanjang dan mengikuti jari. */
@Composable
internal fun StepIndicator(pager: PagerState, count: Int = pager.pageCount) {
    val palette = LocalAetherPalette.current
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val dot = 8.dp.toPx()
        val extra = 18.dp.toPx()
        val gap = 8.dp.toPx()
        var x = (size.width - (dot * count + extra + gap * (count - 1))) / 2f
        val position = pager.currentPage + pager.currentPageOffsetFraction
        repeat(count) { index ->
            val focus = (1f - (position - index).absoluteValue).coerceIn(0f, 1f)
            val width = dot + extra * focus
            drawRoundRect(
                lerp(palette.stroke, palette.accent, focus),
                Offset(x, (size.height - dot) / 2f),
                Size(width, dot),
                CornerRadius(dot / 2f),
            )
            x += width + gap
        }
    }
}

@Composable
internal fun SetupButton(@StringRes label: Int, onClick: () -> Unit) {
    LiquidButton(
        onClick = onClick,
        modifier = Modifier
            .navigationBarsPadding()
            .padding(horizontal = PageEdge, vertical = 12.dp)
            .fillMaxWidth()
            .height(56.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        AnimatedContent(
            targetState = label,
            transitionSpec = {
                (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
            },
            contentAlignment = Alignment.Center,
            label = "setupButton",
        ) { Text(str(it), fontWeight = FontWeight.Bold) }
    }
}

private enum class PermissionState { ASK, CHECKING, GRANTED }

/** Seluruh baris bisa diketuk selama izinnya belum diberikan. */
@Composable
private fun PermissionItem(
    icon: ImageVector,
    @StringRes title: Int,
    @StringRes description: Int,
    granted: Boolean,
    onRequest: () -> Unit,
    loading: Boolean = false,
) {
    val palette = LocalAetherPalette.current
    val reduceMotion = LocalReduceMotionEnabled.current
    val tint by animateColorAsState(if (granted) palette.accent else palette.textSecondary, label = "permissionTint")
    val pop by animateFloatAsState(
        if (granted && !reduceMotion) 1.12f else 1f,
        spring(0.35f, Spring.StiffnessMediumLow),
        label = "permissionPop",
    )
    GroupItem(onClick = onRequest.takeIf { !granted && !loading }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = pop; scaleY = pop })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(str(title), style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                Text(str(description), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
            AnimatedContent(
                targetState = when {
                    granted -> PermissionState.GRANTED
                    loading -> PermissionState.CHECKING
                    else -> PermissionState.ASK
                },
                transitionSpec = {
                    (scaleIn(spring(0.45f, Spring.StiffnessMediumLow), initialScale = 0.4f) + fadeIn()) togetherWith (scaleOut() + fadeOut())
                },
                contentAlignment = Alignment.Center,
                label = "permissionState",
            ) { state ->
                when (state) {
                    PermissionState.GRANTED ->
                        Icon(RemixIcons.CheckCircle, str(R.string.setup_status_granted), tint = palette.accent, modifier = Modifier.size(28.dp))
                    PermissionState.CHECKING -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    PermissionState.ASK ->
                        Text(str(R.string.setup_allow), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.accent)
                }
            }
        }
    }
}
