package com.aether.x.ui.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.R
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.core.permission.RequestFailureReason
import com.aether.x.core.permission.RequestFeedback
import com.aether.x.data.AetherXPreferences
import com.aether.x.ui.components.AetherBackground
import com.aether.x.ui.components.IconBadge
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LiquidToggle
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Setup stays non-blocking: users can enter AetherX without root, while root-only
 * controls remain unavailable until the permission manager grants access.
 * Surfaces intentionally use the shared Liquid Glass implementation so blur,
 * tint and glass strength follow AetherXTheme settings.
 *
 * [onAllComplete] (opsional): dipanggil otomatis ±0,9 dtk setelah SEMUA pemeriksaan
 * (root + 3 izin pendukung) selesai — dipakai onboarding untuk langsung pindah ke
 * halaman 2. Dibiarkan null di layar Kelola Akses supaya tidak menutup sendiri.
 */
@Composable
fun PermissionSetupScreen(
    onContinue: () -> Unit,
    requireAccessToContinue: Boolean = true,
    onAllComplete: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val status by PrivilegeManager.status.collectAsStateWithLifecycle()
    var feedbackText by remember { mutableStateOf<String?>(null) }
    val appPreferences = remember(context.applicationContext) { AetherXPreferences(context.applicationContext) }
    val savedPrefs by appPreferences.preferences.collectAsStateWithLifecycle(initialValue = com.aether.x.data.AppPreferences())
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
    val completedItems = supportingGranted + if (status.rootGranted) 1 else 0

    // Semua pemeriksaan selesai → jeda singkat agar user sempat melihat 100%, lalu
    // otomatis pindah ke halaman 2. Efek dibatalkan sendiri bila status berbalik.
    val allComplete = status.rootGranted && supportingGranted == 3
    val latestOnAllComplete by rememberUpdatedState(onAllComplete)
    LaunchedEffect(allComplete) {
        if (allComplete && latestOnAllComplete != null) {
            delay(900)
            latestOnAllComplete?.invoke()
        }
    }

    LaunchedEffect(feedbackText) {
        if (feedbackText != null) {
            delay(4_000)
            feedbackText = null
        }
    }

    AetherBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SetupHero(completed = completedItems, total = 4, modifier = Modifier.cardEnterAnimation(0))

                SetupGroup(modifier = Modifier.cardEnterAnimation(1)) {
                    SetupItem(
                        icon = RemixIcons.Shield,
                        title = stringResource(R.string.setup_page_access_title),
                        description = stringResource(R.string.setup_method_root_desc),
                        granted = status.rootGranted,
                        loading = status.checkingRoot,
                        onRequest = { PrivilegeManager.requestRoot(context) },
                    )
                    AnimatedVisibility(visible = !status.rootGranted || feedbackText != null) {
                        Column(
                            modifier = Modifier.padding(start = 76.dp, end = 16.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            feedbackText?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (!status.rootGranted) {
                                TextButton(
                                    onClick = { PrivilegeManager.refreshAll() },
                                    enabled = !status.checkingRoot,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier.offset(x = (-12).dp),
                                ) {
                                    Icon(RemixIcons.Refresh, null, Modifier.size(18.dp))
                                    Text(stringResource(R.string.setup_verify_again), Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                    }
                }

                SetupLabel(stringResource(R.string.setup_supporting_title), "$supportingGranted/3")
                SetupGroup(modifier = Modifier.cardEnterAnimation(2)) {
                    SetupItem(
                        icon = RemixIcons.Settings,
                        title = stringResource(R.string.setup_method_write_settings),
                        description = stringResource(R.string.setup_method_write_settings_desc),
                        granted = status.writeSettingsGranted,
                        onRequest = { PrivilegeManager.requestWriteSettings(context) },
                    )
                    SetupItem(
                        icon = RemixIcons.Layers,
                        title = stringResource(R.string.setup_method_overlay),
                        description = stringResource(R.string.setup_method_overlay_desc),
                        granted = status.overlayGranted,
                        onRequest = { PrivilegeManager.requestOverlayPermission(context) },
                    )
                    SetupItem(
                        icon = RemixIcons.NotificationsActive,
                        title = stringResource(R.string.setup_method_notifications),
                        description = stringResource(R.string.setup_method_notifications_desc),
                        granted = status.notificationsGranted,
                        onRequest = { notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) },
                    )
                }

                SetupLabel(stringResource(R.string.setup_extra_title))
                SetupGroup(modifier = Modifier.cardEnterAnimation(3)) {
                    SetupItem(
                        icon = RemixIcons.BatteryChargingFull,
                        title = stringResource(R.string.setup_battery_optimization_title),
                        description = stringResource(R.string.setup_battery_optimization_desc),
                        granted = ignoringBatteryOptimizations,
                        onRequest = { PrivilegeManager.requestIgnoreBatteryOptimizations(context) },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        IconBadge(RemixIcons.Speed, size = 46.dp, shape = RoundedCornerShape(16.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.setup_low_end_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text(stringResource(R.string.setup_low_end_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LiquidToggle(
                            checked = savedPrefs.lowEndMode,
                            onCheckedChange = { enabled -> setupScope.launch { appPreferences.setLowEndMode(enabled) } },
                        )
                    }
                }

                AnimatedContent(targetState = status.rootGranted, label = "setupNote") { rootGranted ->
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(RemixIcons.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            stringResource(if (rootGranted) R.string.setup_safety_note else R.string.setup_limited_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            LiquidButton(
                onClick = onContinue,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .height(56.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                AnimatedContent(
                    targetState = when {
                        !requireAccessToContinue -> R.string.permission_setup_kembali
                        !status.rootGranted -> R.string.setup_open_limited
                        else -> R.string.setup_open_app
                    },
                    label = "setupButton",
                ) { Text(stringResource(it), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Judul dan cincin progres; angkanya naik setiap kali satu izin diberikan. */
@Composable
private fun SetupHero(completed: Int, total: Int, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    val colors = MaterialTheme.colorScheme
    val progress by animateFloatAsState(
        targetValue = completed / total.toFloat(),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
        label = "setupProgress",
    )
    Row(
        modifier = modifier
            .padding(top = 20.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(34.dp))
            .background(Brush.linearGradient(listOf(palette.accentContainer, palette.surface)))
            .padding(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = colors.onSurface)
            Text(stringResource(R.string.setup_subtitle), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Box(
            modifier = Modifier.size(88.dp).drawBehind {
                val stroke = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                val topLeft = Offset(stroke.width / 2, stroke.width / 2)
                val arc = Size(size.width - stroke.width, size.height - stroke.width)
                drawArc(palette.accent.copy(alpha = 0.18f), 0f, 360f, false, topLeft, arc, style = stroke)
                if (progress > 0.005f) drawArc(palette.accent, -90f, 360f * progress, false, topLeft, arc, style = stroke)
            },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(targetState = completed, label = "setupCount") { count ->
                if (count >= total) {
                    Icon(RemixIcons.Check, null, tint = palette.accent, modifier = Modifier.size(36.dp))
                } else {
                    Text("$count/$total", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = colors.onSurface)
                }
            }
        }
    }
}

@Composable
private fun SetupLabel(text: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        trailing?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun SetupGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().aetherCardSurface(shape = RoundedCornerShape(28.dp)).animateContentSize(),
        content = content,
    )
}

@Composable
private fun SetupItem(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    onRequest: () -> Unit,
    loading: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val badge by animateColorAsState(if (granted) colors.primary else colors.primaryContainer, label = "setupBadge")
    val tint by animateColorAsState(if (granted) colors.onPrimary else colors.primary, label = "setupTint")
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBadge(icon, size = 46.dp, shape = RoundedCornerShape(16.dp), container = badge, tint = tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        AnimatedContent(
            targetState = when {
                granted -> 2
                loading -> 1
                else -> 0
            },
            transitionSpec = {
                (scaleIn(spring(0.5f, Spring.StiffnessMediumLow), initialScale = 0.5f) + fadeIn()) togetherWith (scaleOut() + fadeOut())
            },
            contentAlignment = Alignment.Center,
            label = "setupState",
        ) { stateIndex ->
            when (stateIndex) {
                2 -> Icon(RemixIcons.CheckCircle, stringResource(R.string.setup_status_granted), tint = colors.primary, modifier = Modifier.size(28.dp))
                1 -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                else -> FilledTonalButton(onClick = onRequest, contentPadding = PaddingValues(horizontal = 16.dp)) {
                    Text(stringResource(R.string.setup_allow), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
