package com.aether.x.ui.tweak

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.x.AetherXApp
import com.aether.x.R
import com.aether.x.core.apps.DetectedGame
import com.aether.x.core.apps.GameLauncher
import com.aether.x.core.display.DisplayInfo
import com.aether.x.core.display.DisplayInfoProvider
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.core.shell.ShellExecutor
import com.aether.x.core.shell.ShellResult
import com.aether.x.data.AetherXPreferences
import com.aether.x.data.AnimationSpeed
import com.aether.x.data.CpuGovernor
import com.aether.x.data.ExtraTweak
import com.aether.x.data.DeviceId
import com.aether.x.data.TweakRepository
import com.aether.x.data.TweakHistoryRepository
import com.aether.x.data.UserIdRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.aether.x.core.locale.str

data class TweakUiState(
    val displayInfo: DisplayInfo = DisplayInfo(1080, 2400, 420, listOf(60f)),
    val pointerSpeed: Int = 0,
    val touchBoost: Boolean = false,
    val forceMaxRefreshRate: Boolean = false,
    val rotationLockEnabled: Boolean = false,
    val gameModeEnabled: Boolean = false,
    val cpuGovernor: CpuGovernor = CpuGovernor.UNIVERSAL,
    val ramPriorityMode: Boolean = false,
    val thermalThrottleOverride: Boolean = false,
    val gpuPerformanceMode: Boolean = false,
    val ioSchedulerBoost: Boolean = false,
    val killBackgroundApps: Boolean = false,
    val vmHeapBoost: Boolean = false,
    val dozeDisabled: Boolean = false,
    val animationSpeed: AnimationSpeed = AnimationSpeed.DEFAULT,
    val extraTweaks: Set<ExtraTweak> = emptySet(),
    val message: String? = null,
    val detectedGames: List<DetectedGame> = emptyList(),
    val userId: String? = null,
    val isMembershipActive: Boolean = false,
)

class TweakViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TweakRepository()
    private val commandLock = Mutex()
    private val preferences = AetherXPreferences(application)
    private val history = TweakHistoryRepository(application)
    private val userIdRepository = UserIdRepository(preferences, DeviceId.read(application))

    private val _state = MutableStateFlow(TweakUiState())
    val state: StateFlow<TweakUiState> = _state.asStateFlow()

    init {
        // Keep cold-start responsive: package enumeration and device queries run off UI.
        viewModelScope.launch {
            val initialData = withContext(Dispatchers.IO) {
                DisplayInfoProvider.read(application) to GameLauncher.detectInstalled(application)
            }
            _state.update { current ->
                current.copy(displayInfo = initialData.first, detectedGames = initialData.second)
            }
        }

        viewModelScope.launch {
            val saved = preferences.preferences.first()
            _state.update { current ->
                current.copy(
                    pointerSpeed = saved.pointerSpeed,
                    touchBoost = saved.touchBoostEnabled,
                    forceMaxRefreshRate = saved.forceMaxRefreshRate,
                    rotationLockEnabled = saved.rotationLockEnabled,
                    gameModeEnabled = saved.gameModeEnabled,
                    cpuGovernor = saved.cpuGovernor,
                    ramPriorityMode = saved.ramPriorityMode,
                    thermalThrottleOverride = saved.thermalThrottleOverride,
                    gpuPerformanceMode = saved.gpuPerformanceMode,
                    ioSchedulerBoost = saved.ioSchedulerBoost,
                    killBackgroundApps = saved.killBackgroundApps,
                    vmHeapBoost = saved.vmHeapBoost,
                    dozeDisabled = saved.dozeDisabled,
                    animationSpeed = saved.animationSpeed,
                    extraTweaks = saved.extraTweaks,
                )
            }
        }

        resolveAndRecordUserId()

        viewModelScope.launch {
            preferences.preferences.collect { prefs ->
                _state.update { it.copy(isMembershipActive = prefs.isMembershipActive) }
            }
        }
    }

    private fun resolveAndRecordUserId() {

        if (_state.value.userId != null) return

        viewModelScope.launch {
            val id = userIdRepository.resolveUserId()
            _state.update { it.copy(userId = id) }
        }
    }

    fun retryResolveUserIdIfMissing() {
        resolveAndRecordUserId()
    }

    fun refreshDetectedGames() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val games = withContext(Dispatchers.IO) { GameLauncher.detectInstalled(app) }
            _state.update { it.copy(detectedGames = games) }
        }
    }

    fun launchGame(packageName: String) {
        val app = getApplication<Application>()
        val launched = GameLauncher.launch(app, packageName)
        if (!launched) {
            _state.update { it.copy(message = appString(R.string.tweak_game_launch_failed)) }
        }
    }

    fun onPointerSpeedChange(value: Float) {
        _state.update { it.copy(pointerSpeed = value.toInt()) }
    }

    fun onPointerSpeedChangeFinished(activity: Activity? = null) {
        val speed = _state.value.pointerSpeed
        applyAndPersist(activity, str(R.string.tweak_kecepatan_pointer, speed), revert = { it.copy(pointerSpeed = preferences.preferences.first().pointerSpeed) }) { executor -> repository.applyPointerSpeed(executor, speed) }
    }

    fun onTouchBoostChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.touchBoost
        _state.update { it.copy(touchBoost = checked) }
        applyAndPersist(activity, str(R.string.tweak_touch_boost_2, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(touchBoost = previous) }) { executor -> repository.applyTouchBoost(executor, checked) }
    }

    fun onForceRefreshChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.forceMaxRefreshRate
        _state.update { it.copy(forceMaxRefreshRate = checked) }
        applyAndPersist(activity, str(R.string.tweak_refresh_rate_maksimal, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(forceMaxRefreshRate = previous) }) { executor ->
            repository.applyRefreshRate(executor, checked, _state.value.displayInfo.maxRefreshRate)
        }
    }

    fun onRotationLockChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.rotationLockEnabled
        _state.update { it.copy(rotationLockEnabled = checked) }
        applyAndPersist(activity, str(R.string.tweak_kunci_orientasi, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(rotationLockEnabled = previous) }) { executor ->
            repository.applyRotationLock(executor, checked)
        }
    }

    fun onGameModeChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.gameModeEnabled
        _state.update { it.copy(gameModeEnabled = checked) }
        applyAndPersist(activity, str(R.string.tweak_game_mode_2, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(gameModeEnabled = previous) }) { executor -> repository.applyGameMode(executor, checked) }
    }

    fun onCpuGovernorChange(governor: CpuGovernor, activity: Activity? = null) {
        val previous = _state.value.cpuGovernor
        _state.update { it.copy(cpuGovernor = governor) }
        applyAndPersist(activity, str(R.string.tweak_cpu_governor_2, governor.name), revert = { it.copy(cpuGovernor = previous) }) { executor -> repository.applyCpuGovernor(executor, governor) }
    }

    fun onRamPriorityModeChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.ramPriorityMode
        _state.update { it.copy(ramPriorityMode = checked) }
        applyAndPersist(activity, str(R.string.tweak_ram_priority_2, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(ramPriorityMode = previous) }) { executor -> repository.applyRamPriority(executor, checked) }
    }

    fun onThermalThrottleOverrideChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.thermalThrottleOverride
        _state.update { it.copy(thermalThrottleOverride = checked) }
        applyAndPersist(activity, str(R.string.tweak_thermal_override, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(thermalThrottleOverride = previous) }) { executor -> repository.applyThermalThrottleOverride(executor, checked) }
    }

    fun onGpuPerformanceModeChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.gpuPerformanceMode
        _state.update { it.copy(gpuPerformanceMode = checked) }
        applyAndPersist(activity, str(R.string.tweak_gpu_performance_2, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(gpuPerformanceMode = previous) }) { executor -> repository.applyGpuPerformanceMode(executor, checked) }
    }

    fun onIoSchedulerBoostChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.ioSchedulerBoost
        _state.update { it.copy(ioSchedulerBoost = checked) }
        applyAndPersist(activity, str(R.string.tweak_i_o_scheduler_boost, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(ioSchedulerBoost = previous) }) { executor -> repository.applyIoSchedulerBoost(executor, checked) }
    }

    fun onKillBackgroundAppsChange(checked: Boolean, activity: Activity? = null) {
        if (!checked) return
        _state.update { it.copy(killBackgroundApps = true) }
        viewModelScope.launch {
            val executor = PrivilegeManager.getExecutorAwaitingConnection()
            if (executor == null) {
                _state.update { it.copy(message = appString(R.string.tweak_no_access_toast)) }
            } else {
                val result = repository.applyKillBackgroundApps(executor)
                history.record(str(R.string.tweak_tweak_sistem), str(R.string.tweak_bersihkan_aplikasi_latar), result.success)
                _state.update {
                    it.copy(
                        message = if (result.success) {
                            appString(R.string.tweak_kill_background_toast)
                        } else {
                            appString(R.string.tweak_command_failed_toast)
                        },
                    )
                }
            }
            _state.update { it.copy(killBackgroundApps = false) }

            maybeShowAd(activity)
        }
    }

    fun onVmHeapBoostChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.vmHeapBoost
        _state.update { it.copy(vmHeapBoost = checked) }
        applyAndPersist(activity, str(R.string.tweak_vm_heap_boost_2, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(vmHeapBoost = previous) }) { executor -> repository.applyVmHeapBoost(executor, checked) }
    }

    fun onDozeDisabledChange(checked: Boolean, activity: Activity? = null) {
        val previous = _state.value.dozeDisabled
        _state.update { it.copy(dozeDisabled = checked) }
        applyAndPersist(activity, str(R.string.tweak_doze_disable, str(if (checked) R.string.state_on else R.string.state_off)), revert = { it.copy(dozeDisabled = previous) }) { executor -> repository.applyDozeDisable(executor, checked) }
    }

    fun onAnimationSpeedChange(speed: AnimationSpeed, label: String, activity: Activity? = null) {
        val previous = _state.value.animationSpeed
        _state.update { it.copy(animationSpeed = speed) }
        applyAndPersist(activity, label, revert = { it.copy(animationSpeed = previous) }) { executor ->
            repository.applyAnimationSpeed(executor, speed)
        }
    }

    fun onExtraTweakChange(tweak: ExtraTweak, checked: Boolean, label: String, activity: Activity? = null) {
        fun Set<ExtraTweak>.with(on: Boolean) = if (on) this + tweak else this - tweak
        _state.update { it.copy(extraTweaks = it.extraTweaks.with(checked)) }
        applyAndPersist(
            activity,
            "$label → ${str(if (checked) R.string.state_on else R.string.state_off)}",
            revert = { it.copy(extraTweaks = it.extraTweaks.with(!checked)) },
        ) { executor -> repository.applyExtra(executor, tweak, checked) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    fun resetTweaks(activity: Activity? = null) {
        viewModelScope.launch {
            val executor = PrivilegeManager.getExecutorAwaitingConnection()
            if (executor == null) {
                _state.update { it.copy(message = appString(R.string.tweak_no_access_toast)) }
                return@launch
            }
            val resetSucceeded = commandLock.withLock {
                buildList {
                    add(repository.applyPointerSpeed(executor, 0))
                    add(repository.applyTouchBoost(executor, false))
                    add(repository.applyRefreshRate(executor, enabled = false, maxHz = 60f))
                    add(repository.applyRotationLock(executor, locked = false))
                    add(repository.applyGameMode(executor, false))
                    addAll(repository.resetRootTweaksOnly(executor))
                    add(repository.applyDozeDisable(executor, false))
                    addAll(repository.resetExtras(executor))
                }.all { it.success }
            }
            history.record(str(R.string.tweak_reset_tweak), str(R.string.tweak_mengembalikan_konfigurasi_utama), resetSucceeded)
            preferences.clearTweakState()
            _state.update {
                it.copy(
                    pointerSpeed = 0,
                    touchBoost = false,
                    forceMaxRefreshRate = false,
                    rotationLockEnabled = false,
                    gameModeEnabled = false,
                    cpuGovernor = CpuGovernor.UNIVERSAL,
                    ramPriorityMode = false,
                    thermalThrottleOverride = false,
                    gpuPerformanceMode = false,
                    ioSchedulerBoost = false,
                    killBackgroundApps = false,
                    vmHeapBoost = false,
                    dozeDisabled = false,
                    animationSpeed = AnimationSpeed.DEFAULT,
                    extraTweaks = emptySet(),
                    message = appString(if (resetSucceeded) R.string.tweak_reset_toast else R.string.tweak_reset_partial),
                )
            }
            maybeShowAd(activity)
        }
    }

    /**
     * Jalankan tweak lalu simpan. Switch sudah digeser lebih dulu oleh pemanggil agar terasa
     * responsif; bila perintah gagal, [revert] mengembalikannya supaya UI selalu jujur.
     */
    private fun applyAndPersist(
        activity: Activity?,
        actionLabel: String,
        revert: suspend (TweakUiState) -> TweakUiState,
        action: suspend (ShellExecutor) -> ShellResult,
    ) {
        viewModelScope.launch {
            val executor = PrivilegeManager.getExecutorAwaitingConnection()
            val succeeded = executor != null && commandLock.withLock { action(executor) }.success
            history.record(str(R.string.tweak_tweak_sistem), actionLabel, succeeded)
            if (!succeeded) {
                val message = appString(
                    if (executor == null) R.string.tweak_no_access_toast else R.string.tweak_command_failed_toast,
                )
                _state.value = revert(_state.value).copy(message = message)
                return@launch
            }
            val s = _state.value
            preferences.saveTweakState(
                pointerSpeed = s.pointerSpeed,
                touchBoostEnabled = s.touchBoost,
                forceMaxRefreshRate = s.forceMaxRefreshRate,
                rotationLockEnabled = s.rotationLockEnabled,
                gameModeEnabled = s.gameModeEnabled,
                cpuGovernor = s.cpuGovernor,
                ramPriorityMode = s.ramPriorityMode,
                thermalThrottleOverride = s.thermalThrottleOverride,
                gpuPerformanceMode = s.gpuPerformanceMode,
                ioSchedulerBoost = s.ioSchedulerBoost,
                killBackgroundApps = s.killBackgroundApps,
                vmHeapBoost = s.vmHeapBoost,
                dozeDisabled = s.dozeDisabled,
                animationSpeed = s.animationSpeed,
                extraTweaks = s.extraTweaks,
            )
            maybeShowAd(activity)
        }
    }

    private suspend fun maybeShowAd(activity: Activity?) {
        if (activity == null) return
        val isMember = preferences.preferences.first().isMembershipActive
        AetherXApp.interstitialAdGate.maybeShow(activity, isMember = isMember)
    }

    private fun appString(resId: Int): String {
        val text = getApplication<Application>().getString(resId)
        return text
    }
}
