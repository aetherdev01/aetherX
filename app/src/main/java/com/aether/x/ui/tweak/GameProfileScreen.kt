package com.aether.x.ui.tweak

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.apps.InstalledGameEntry
import com.aether.x.core.locale.str
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.data.GameMode
import com.aether.x.data.GameProfile
import com.aether.x.ui.components.IconBadge
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.LiquidPillOption
import com.aether.x.ui.components.LiquidPillTabs
import com.aether.x.ui.components.SectionCard
import com.aether.x.ui.components.StatusPill
import com.aether.x.ui.components.TweakSwitch
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.AccentBlue
import com.aether.x.ui.theme.AccentGreen
import com.aether.x.ui.theme.LocalAetherPalette
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.theme.StrokeSubtle
import com.aether.x.ui.theme.TextMuted
import com.aether.x.ui.theme.TextPrimary
import com.aether.x.ui.theme.TextSecondary

@Composable
fun GameProfileScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: GameProfileViewModel = viewModel(),
) {
    val privilegeStatus by PrivilegeManager.status.collectAsStateWithLifecycle()

    if (!privilegeStatus.rootGranted) {
        GameProfileRootRequiredNotice(modifier = modifier, contentPadding = contentPadding)
        return
    }

    val state by viewModel.state.collectAsStateWithLifecycle()

    Box(modifier = modifier.fillMaxSize().padding(contentPadding)) {
        val reduceMotion = LocalReduceMotionEnabled.current
        BackHandler(enabled = state.selectedPackage != null, onBack = viewModel::clearSelection)
        AnimatedContent(
            targetState = state.selectedPackage != null,
            transitionSpec = {
                if (reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val direction = if (targetState) 1 else -1
                    (slideInHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { direction * it / 4 } + fadeIn(tween(240))) togetherWith
                        (slideOutHorizontally(tween(240)) { -direction * it / 8 } + fadeOut(tween(160)))
                }
            },
            label = "gameProfilePane",
        ) { showDetail ->
            if (showDetail) {
                GameProfileDetailPane(state = state, viewModel = viewModel, onBack = viewModel::clearSelection)
            } else {
                GameProfileListPane(
                    state = state,
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    onSelectGame = viewModel::selectGame,
                )
            }
        }
    }
}

@Composable
private fun GameProfileRootRequiredNotice(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    Box(
        modifier = modifier.fillMaxSize().padding(contentPadding).padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .aetherCardSurface(shape = MaterialTheme.shapes.extraLarge)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = RemixIcons.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = stringResource(R.string.game_profile_root_required_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.game_profile_root_required_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StatusPill(
                text = str(R.string.game_profile_akses_root_dibutuhkan),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                leadingIcon = RemixIcons.Lock,
            )
        }
    }
}

@Composable
private fun GameProfileListPane(
    state: GameProfileUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectGame: (String) -> Unit,
) {
    val configuredProfiles = state.profiles.values.count { countEnabledTweaks(it) > 0 }
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header") {
            GameProfileHeaderCard(
                isActive = state.activeGameProfilePackage != null,
                detected = state.installedGames.size,
                configured = configuredProfiles,
                modifier = Modifier.cardEnterAnimation(0),
            )
        }
        item(key = "search") {
            TextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).cardEnterAnimation(1),
                placeholder = { Text(stringResource(R.string.game_profile_search_hint)) },
                leadingIcon = { Icon(RemixIcons.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
        when {
            state.loadingGames -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            state.filteredGames.isEmpty() -> item(key = "empty") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconBadge(RemixIcons.SportsEsports, size = 64.dp)
                    Text(stringResource(R.string.game_profile_empty_list), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            else -> items(state.filteredGames, key = { it.packageName }) { entry ->
                GameListRow(
                    entry = entry,
                    isActive = entry.packageName == state.activeGameProfilePackage,
                    configuredTweakCount = state.profiles[entry.packageName]?.let { countEnabledTweaks(it) } ?: 0,
                    onClick = { onSelectGame(entry.packageName) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        item(key = "note") {
            Text(
                text = stringResource(R.string.game_profile_scope_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun GameProfileHeaderCard(isActive: Boolean, detected: Int, configured: Int, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(Brush.linearGradient(listOf(palette.accentContainer, palette.surface)))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(RemixIcons.SportsEsports, shape = RoundedCornerShape(18.dp), container = palette.accent, tint = palette.onAccent)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(if (isActive) R.string.game_profile_profil_game_aktif else R.string.game_profile_menunggu_game),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = stringResource(R.string.game_profile_personalisasi_preset_dan_kontrol_perform),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
        Row {
            ProfileMetric(detected, stringResource(R.string.game_profile_game_terdeteksi), Modifier.weight(1f))
            ProfileMetric(configured, stringResource(R.string.game_profile_profil_disetel), Modifier.weight(1f))
        }
    }
}

@Composable
private fun ProfileMetric(value: Int, label: String, modifier: Modifier = Modifier) {
    val shown by animateIntAsState(value, tween(700), label = "profileMetric")
    Column(modifier = modifier) {
        Text("$shown", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GameListRow(
    entry: InstalledGameEntry,
    isActive: Boolean,
    configuredTweakCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val source = rememberPressScaleInteractionSource()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(source, 0.97f)
            .aetherCardSurface(shape = RoundedCornerShape(24.dp))
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(bitmap = entry.icon, contentDescription = null, modifier = Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(entry.label, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = when {
                    isActive -> stringResource(R.string.game_profile_active_badge)
                    configuredTweakCount > 0 -> stringResource(R.string.game_profile_configured_badge, configuredTweakCount)
                    else -> stringResource(R.string.game_profile_profil_default_belum_disesuaikan)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isActive || configuredTweakCount > 0) colors.primary else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(RemixIcons.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun GameProfileDetailPane(
    state: GameProfileUiState,
    viewModel: GameProfileViewModel,
    onBack: () -> Unit,
) {
    val selectedEntry = state.installedGames.firstOrNull { it.packageName == state.selectedPackage }
    val profile = state.selectedProfile ?: return
    val activeTweakCount = countEnabledTweaks(profile)
    val totalTweakCount = 7

    val context = LocalContext.current
    val activity = context as? Activity

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = RemixIcons.ArrowBack,
                    contentDescription = str(R.string.game_profile_kembali_ke_daftar_game),
                    tint = TextPrimary,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = str(R.string.game_profile_konfigurasi_game),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                )
                Text(
                    text = str(R.string.game_profile_atur_mode_dan_kontrol_yang),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        if (selectedEntry != null) {
            GameIdentityCard(
                entry = selectedEntry,
                isActive = selectedEntry.packageName == state.activeGameProfilePackage,
                activeTweakCount = activeTweakCount,
                totalTweakCount = totalTweakCount,
            )

            SectionCard(title = stringResource(R.string.game_profile_app_info_title), canCollapse = false, watermarkIcon = RemixIcons.Info) {
                GameInfoRow(
                    label = stringResource(R.string.game_profile_app_info_package),
                    value = selectedEntry.packageName,
                )
            }
        }

        SectionCard(title = stringResource(R.string.game_profile_mode_label), watermarkIcon = RemixIcons.SportsEsports) {
            GameModeSelector(
                selected = profile.gameMode,
                onSelect = { mode -> viewModel.onGameModeChange(mode, activity) },
            )
        }

        SectionCard(title = stringResource(R.string.game_profile_category_cpu), watermarkIcon = RemixIcons.Memory) {
            TweakSwitch(
                label = stringResource(R.string.tweak_cpu_performance),
                description = stringResource(R.string.tweak_cpu_performance_desc),
                checked = profile.cpuPerformanceMode,
                onCheckedChange = { checked -> viewModel.onCpuPerformanceModeChange(checked, activity) },
                icon = RemixIcons.Speed,
            )
            TweakSwitch(
                label = stringResource(R.string.tweak_ram_priority),
                description = stringResource(R.string.tweak_ram_priority_desc),
                checked = profile.ramPriorityMode,
                onCheckedChange = { checked -> viewModel.onRamPriorityModeChange(checked, activity) },
                icon = RemixIcons.Memory,
            )
        }

        SectionCard(title = stringResource(R.string.game_profile_category_gpu), watermarkIcon = RemixIcons.DeveloperBoard) {
            TweakSwitch(
                label = stringResource(R.string.tweak_gpu_performance),
                description = stringResource(R.string.tweak_gpu_performance_desc),
                checked = profile.gpuPerformanceMode,
                onCheckedChange = { checked -> viewModel.onGpuPerformanceModeChange(checked, activity) },
                icon = RemixIcons.DeveloperBoard,
            )
            TweakSwitch(
                label = stringResource(R.string.tweak_thermal_throttle),
                description = stringResource(R.string.tweak_thermal_throttle_desc),
                checked = profile.thermalThrottleOverride,
                onCheckedChange = { checked -> viewModel.onThermalThrottleOverrideChange(checked, activity) },
                icon = RemixIcons.Thermostat,
            )

            TweakSwitch(
                label = stringResource(R.string.tweak_gpu_rendering_priority),
                description = stringResource(R.string.tweak_gpu_rendering_priority_desc),
                checked = profile.gpuRenderingPriority,
                onCheckedChange = { checked -> viewModel.onGpuRenderingPriorityChange(checked, activity) },
                icon = RemixIcons.Bolt,
            )
        }

        SectionCard(title = stringResource(R.string.game_profile_category_system), watermarkIcon = RemixIcons.Build) {
            TweakSwitch(
                label = stringResource(R.string.tweak_io_scheduler_boost),
                description = stringResource(R.string.tweak_io_scheduler_boost_desc),
                checked = profile.ioSchedulerBoost,
                onCheckedChange = { checked -> viewModel.onIoSchedulerBoostChange(checked, activity) },
                icon = RemixIcons.SdStorage,
            )
            TweakSwitch(
                label = stringResource(R.string.tweak_vm_heap_boost),
                description = stringResource(R.string.tweak_vm_heap_boost_desc),
                checked = profile.vmHeapBoost,
                onCheckedChange = { checked -> viewModel.onVmHeapBoostChange(checked, activity) },
                icon = RemixIcons.Memory,
            )
        }

        LiquidOutlinedButton(
            onClick = { viewModel.resetSelectedProfile(activity) },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            border = androidx.compose.foundation.BorderStroke(1.dp, StrokeSubtle),
        ) {
            Text(
                text = stringResource(R.string.game_profile_reset_button),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun GameIdentityCard(
    entry: InstalledGameEntry,
    isActive: Boolean,
    activeTweakCount: Int,
    totalTweakCount: Int,
) {
    SectionCard(title = null, watermarkIcon = RemixIcons.Apps) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                bitmap = entry.icon,
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.medium),
            )
            Column(modifier = Modifier.padding(start = 14.dp)) {
                Text(
                    text = entry.label,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
                Text(
                    text = if (activeTweakCount > 0) {
                        stringResource(R.string.game_profile_summary_active_count, activeTweakCount, totalTweakCount)
                    } else {
                        stringResource(R.string.game_profile_summary_inactive)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (activeTweakCount > 0) AccentBlue else TextMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (isActive) {
                    StatusPill(
                        text = stringResource(R.string.game_profile_active_badge),
                        containerColor = AccentGreen.copy(alpha = 0.16f),
                        contentColor = AccentGreen,
                        dotColor = AccentGreen,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GameModeSelector(
    selected: GameMode,
    onSelect: (GameMode) -> Unit,
) {
    val modes = listOf(GameMode.LOW, GameMode.MID, GameMode.BOOST)
    LiquidPillTabs(
        options = listOf(
            LiquidPillOption(stringResource(R.string.game_profile_mode_low)),
            LiquidPillOption(stringResource(R.string.game_profile_mode_mid)),
            LiquidPillOption(stringResource(R.string.game_profile_mode_boost)),
        ),
        selectedIndex = modes.indexOf(selected).coerceAtLeast(0),
        onSelect = { onSelect(modes[it]) },
    )
}

@Composable
private fun GameInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
        )
    }
}

private fun countEnabledTweaks(profile: GameProfile): Int = listOf(
    profile.cpuPerformanceMode,
    profile.ramPriorityMode,
    profile.thermalThrottleOverride,
    profile.gpuPerformanceMode,
    profile.gpuRenderingPriority,
    profile.ioSchedulerBoost,
    profile.vmHeapBoost,
).count { it }
