package com.aether.x.ui.tweak

import com.aether.x.ui.components.slideSpring
import com.aether.x.ui.components.pressBounce
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.aether.x.ui.components.AetherToggle
import com.aether.x.ui.components.activationWave
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.R
import com.aether.x.core.apps.GameLaunchTracker
import com.aether.x.core.apps.InstalledGameEntry
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.data.GameMode
import com.aether.x.data.GameProfile
import com.aether.x.ui.components.IconBadge
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.LiquidPillOption
import com.aether.x.ui.components.LiquidPillTabs
import com.aether.x.ui.components.LocalHapticEnabled
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.performIfEnabled
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import kotlinx.coroutines.launch

/** Satu-satunya jarak tepi layar di halaman ini. Pemanggil tidak boleh menambah padding samping. */
private val Edge = 12.dp
private val RowInset = 16.dp
private val GroupCorner = 24.dp

private class ProfileTweak(
    @StringRes val label: Int,
    @StringRes val description: Int,
    val icon: ImageVector,
    val isOn: (GameProfile) -> Boolean,
    val set: GameProfileViewModel.(Boolean, Activity?) -> Unit,
)

private val CpuTweaks = listOf(
    ProfileTweak(R.string.tweak_cpu_performance, R.string.game_profile_desc_cpu, RemixIcons.Speed,
        { it.cpuPerformanceMode }, { on, activity -> onCpuPerformanceModeChange(on, activity) }),
    ProfileTweak(R.string.tweak_ram_priority, R.string.game_profile_desc_ram, RemixIcons.Memory,
        { it.ramPriorityMode }, { on, activity -> onRamPriorityModeChange(on, activity) }),
)
private val GpuTweaks = listOf(
    ProfileTweak(R.string.tweak_gpu_performance, R.string.game_profile_desc_gpu, RemixIcons.DeveloperBoard,
        { it.gpuPerformanceMode }, { on, activity -> onGpuPerformanceModeChange(on, activity) }),
    ProfileTweak(R.string.tweak_gpu_rendering_priority, R.string.game_profile_desc_render, RemixIcons.Bolt,
        { it.gpuRenderingPriority }, { on, activity -> onGpuRenderingPriorityChange(on, activity) }),
    ProfileTweak(R.string.tweak_thermal_throttle, R.string.game_profile_desc_thermal, RemixIcons.Thermostat,
        { it.thermalThrottleOverride }, { on, activity -> onThermalThrottleOverrideChange(on, activity) }),
)
private val SystemTweaks = listOf(
    ProfileTweak(R.string.tweak_io_scheduler_boost, R.string.game_profile_desc_io, RemixIcons.SdStorage,
        { it.ioSchedulerBoost }, { on, activity -> onIoSchedulerBoostChange(on, activity) }),
    ProfileTweak(R.string.tweak_vm_heap_boost, R.string.game_profile_desc_heap, RemixIcons.Layers,
        { it.vmHeapBoost }, { on, activity -> onVmHeapBoostChange(on, activity) }),
)
private val AllTweaks = CpuTweaks + GpuTweaks + SystemTweaks
private val Modes = listOf(GameMode.LOW, GameMode.MID, GameMode.BOOST)

private fun GameProfile.enabledCount() = AllTweaks.count { it.isOn(this) }

/** Mode yang isinya persis sama dengan tweak yang menyala, atau null kalau sudah diubah sendiri. */
private fun GameProfile.matchingMode(): GameMode? =
    Modes.firstOrNull { GameProfile.withGameMode(this, it).copy(gameMode = gameMode) == this }

@Composable
fun GameProfileScreen(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    viewModel: GameProfileViewModel = viewModel(),
) {
    val privilege by PrivilegeManager.status.collectAsStateWithLifecycle()
    if (!privilege.rootGranted) {
        RootRequired(modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, bottom = bottomPadding))
        return
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val reduceMotion = LocalReduceMotionEnabled.current
    BackHandler(enabled = state.selectedPackage != null, onBack = viewModel::clearSelection)

    // Paket ikut jadi target supaya isi detail tetap ada selama animasi keluar.
    AnimatedContent(
        targetState = state.selectedPackage,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            if (reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val direction = if (targetState != null) 1 else -1
                (slideInHorizontally(slideSpring(0.9f, Spring.StiffnessMediumLow)) { direction * it / 4 } + fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(tween(240)) { -direction * it / 8 } + fadeOut(tween(160)))
            }
        },
        label = "gameProfilePane",
    ) { packageName ->
        if (packageName == null) {
            GameListPane(state, bottomPadding, viewModel::onSearchQueryChange, viewModel::selectGame)
        } else {
            GameDetailPane(packageName, state, bottomPadding, viewModel)
        }
    }
}

// region Daftar

@Composable
private fun GameListPane(
    state: GameProfileUiState,
    bottomPadding: Dp,
    onSearch: (String) -> Unit,
    onSelect: (String) -> Unit,
) {
    val palette = LocalAetherPalette.current
    val (configured, others) = remember(state.filteredGames, state.profiles) {
        state.filteredGames.partition { (state.profiles[it.packageName]?.enabledCount() ?: 0) > 0 }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Edge, end = Edge, top = 8.dp, bottom = bottomPadding + 24.dp),
    ) {
        item(key = "search") {
            TextField(
                value = state.searchQuery,
                onValueChange = onSearch,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.game_profile_search_hint)) },
                leadingIcon = { Icon(RemixIcons.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
        when {
            state.loadingGames -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(56.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }
            state.filteredGames.isEmpty() -> item(key = "empty") {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    IconBadge(RemixIcons.SportsEsports, size = 64.dp)
                    Text(
                        stringResource(
                            if (state.searchQuery.isBlank()) R.string.game_profile_empty_list
                            else R.string.game_library_tidak_ada_game_yang_cocok,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            else -> {
                gameGroup(R.string.game_profile_group_configured, configured, state, onSelect)
                gameGroup(R.string.game_profile_group_other, others, state, onSelect)
            }
        }
        item(key = "note") {
            Text(
                stringResource(R.string.game_profile_scope_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
                modifier = Modifier.padding(start = RowInset, end = RowInset, top = 20.dp),
            )
        }
    }
}

private fun LazyListScope.gameGroup(
    @StringRes title: Int,
    games: List<InstalledGameEntry>,
    state: GameProfileUiState,
    onSelect: (String) -> Unit,
) {
    if (games.isEmpty()) return
    item(key = "title_$title") { GroupTitle(stringResource(title), "${games.size}", Modifier.animateItem()) }
    itemsIndexed(games, key = { _, game -> game.packageName }) { index, game ->
        GameRow(
            game = game,
            profile = state.profiles[game.packageName],
            isActive = game.packageName == state.activeGameProfilePackage,
            shape = groupShape(index, games.lastIndex),
            onClick = { onSelect(game.packageName) },
            modifier = Modifier.animateItem().padding(bottom = 2.dp),
        )
    }
}

@Composable
private fun GameRow(
    game: InstalledGameEntry,
    profile: GameProfile?,
    isActive: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAetherPalette.current
    val count = profile?.enabledCount() ?: 0
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = RowInset, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(game.icon, contentDescription = null, modifier = Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                game.label,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    isActive -> stringResource(R.string.game_profile_active_badge)
                    count > 0 -> stringResource(R.string.game_profile_configured_badge, count)
                    else -> stringResource(R.string.game_profile_not_configured)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isActive) palette.accent else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (profile != null && count > 0) {
            Text(
                stringResource(profile.matchingMode()?.label ?: R.string.game_profile_custom),
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.accentContainer)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        Icon(RemixIcons.ChevronRight, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(20.dp))
    }
}

// endregion

// region Detail

@Composable
private fun GameDetailPane(
    packageName: String,
    state: GameProfileUiState,
    bottomPadding: Dp,
    viewModel: GameProfileViewModel,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val palette = LocalAetherPalette.current
    val game = state.installedGames.firstOrNull { it.packageName == packageName }
    val profile = state.profiles[packageName] ?: GameProfile.default(packageName)
    val matching = profile.matchingMode()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Edge, end = Edge, top = 4.dp, bottom = bottomPadding + 24.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton(onClick = viewModel::clearSelection, modifier = Modifier.pressBounce()) {
                Icon(RemixIcons.ArrowBack, stringResource(R.string.game_profile_kembali_ke_daftar_game), tint = palette.textPrimary)
            }
            if (game != null) {
                Image(game.icon, contentDescription = null, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    game?.label ?: packageName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val active = packageName == state.activeGameProfilePackage
                Text(
                    if (active) stringResource(R.string.game_profile_active_badge) else packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) palette.accent else palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (game != null) {
                IconButton(
                    onClick = { scope.launch { GameLaunchTracker.launchAndTrack(context, packageName) } },
                    modifier = Modifier.pressBounce().size(48.dp).clip(CircleShape).background(palette.accent),
                ) {
                    Icon(RemixIcons.PlayArrow, stringResource(R.string.game_library_mainkan, game.label), tint = palette.onAccent)
                }
            }
        }

        GroupTitle(
            stringResource(R.string.game_profile_mode_label),
            stringResource(R.string.game_profile_summary_active_count, profile.enabledCount(), AllTweaks.size),
        )
        LiquidPillTabs(
            options = Modes.map { LiquidPillOption(stringResource(it.label)) },
            selectedIndex = Modes.indexOf(matching ?: profile.gameMode),
            onSelect = { viewModel.onGameModeChange(Modes[it], activity) },
        )
        Text(
            stringResource(
                when (matching) {
                    GameMode.LOW -> R.string.game_profile_mode_low_desc
                    GameMode.MID -> R.string.game_profile_mode_mid_desc
                    GameMode.BOOST -> R.string.game_profile_mode_boost_desc
                    null -> R.string.game_profile_mode_custom_desc
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            modifier = Modifier.padding(start = RowInset, end = RowInset, top = 8.dp),
        )

        TweakGroup(R.string.game_profile_category_cpu, CpuTweaks, profile, viewModel, activity)
        TweakGroup(R.string.game_profile_category_gpu, GpuTweaks, profile, viewModel, activity)
        TweakGroup(R.string.game_profile_category_system, SystemTweaks, profile, viewModel, activity)

        TextButton(
            onClick = { viewModel.resetSelectedProfile(activity) },
            enabled = packageName in state.profiles,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).pressBounce().height(48.dp),
        ) { Text(stringResource(R.string.game_profile_reset_button)) }
    }
}

@Composable
private fun TweakGroup(
    @StringRes title: Int,
    tweaks: List<ProfileTweak>,
    profile: GameProfile,
    viewModel: GameProfileViewModel,
    activity: Activity?,
) {
    GroupTitle(stringResource(title), "${tweaks.count { it.isOn(profile) }}/${tweaks.size}")
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        tweaks.forEachIndexed { index, tweak ->
            TweakRow(
                tweak = tweak,
                checked = tweak.isOn(profile),
                shape = groupShape(index, tweaks.lastIndex),
                onChange = { on -> tweak.set(viewModel, on, activity) },
            )
        }
    }
}

/** Seluruh baris bisa diketuk, bukan hanya switch-nya. */
@Composable
private fun TweakRow(tweak: ProfileTweak, checked: Boolean, shape: Shape, onChange: (Boolean) -> Unit) {
    val palette = LocalAetherPalette.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalHapticEnabled.current
    val source = remember { MutableInteractionSource() }
    val iconTint by animateColorAsState(if (checked) palette.accent else palette.textMuted, label = "tweakIcon")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface)
            .activationWave(checked)
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Switch,
            ) {
                haptic.performIfEnabled(hapticEnabled, HapticFeedbackType.LongPress)
                onChange(it)
            }
            .padding(horizontal = RowInset, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(tweak.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(tweak.label), style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            Text(stringResource(tweak.description), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        AetherToggle(checked = checked, onCheckedChange = null, interactionSource = source)
    }
}

// endregion

private val GameMode.label: Int
    @StringRes get() = when (this) {
        GameMode.LOW -> R.string.game_profile_mode_low
        GameMode.MID -> R.string.game_profile_mode_mid
        GameMode.BOOST -> R.string.game_profile_mode_boost
    }

/** Baris satu grup menyatu: hanya ujung atas dan bawah yang melengkung penuh. */
private fun groupShape(index: Int, lastIndex: Int): Shape {
    val top = if (index == 0) GroupCorner else 6.dp
    val bottom = if (index == lastIndex) GroupCorner else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
private fun GroupTitle(title: String, trailing: String, modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    Row(
        modifier.fillMaxWidth().padding(start = RowInset, end = RowInset, top = 22.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Text(trailing, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
    }
}

@Composable
private fun RootRequired(modifier: Modifier = Modifier) {
    val palette = LocalAetherPalette.current
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(RemixIcons.Lock, size = 72.dp)
        Text(
            stringResource(R.string.game_profile_root_required_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
        )
        Text(
            stringResource(R.string.game_profile_root_required_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
        )
        LiquidButton(onClick = { PrivilegeManager.requestRoot() }) {
            Text(stringResource(R.string.game_profile_request_root))
        }
    }
}
