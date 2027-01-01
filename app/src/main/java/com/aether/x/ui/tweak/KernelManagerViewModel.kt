package com.aether.x.ui.tweak

import com.aether.x.core.kernel.KernelWrite
import com.aether.x.core.kernel.KernelTrial
import com.aether.x.core.kernel.KernelPresets
import com.aether.x.core.kernel.KernelPreset
import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.x.AetherXApp
import com.aether.x.R
import com.aether.x.core.ads.RewardGate
import com.aether.x.core.ads.RewardGateResult
import com.aether.x.core.kernel.CpuCoreInfo
import com.aether.x.core.kernel.GpuInfo
import com.aether.x.core.kernel.KernelInfoReader
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.core.shell.ShellExecutor
import com.aether.x.data.AetherXPreferences
import com.aether.x.data.TweakHistoryRepository
import com.aether.x.ui.components.showAetherToast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.aether.x.core.locale.str

data class KernelManagerUiState(
    val loading: Boolean = true,
    val cpuCores: List<CpuCoreInfo> = emptyList(),
    val gpu: GpuInfo? = null,
    val kernelVersion: String? = null,
    val message: String? = null,
    /** Naik tiap pembacaan ulang, supaya slider kembali ke nilai asli kalau kernel menolak. */
    val revision: Int = 0,
    val applyingPreset: KernelPreset? = null,
    /** Non-null kalau preset ini kena kuota gratis habis & butuh nonton
     * iklan dulu — lihat KDoc [KernelManagerViewModel.applyPreset]. */
    val pendingPresetRequiresAd: KernelPreset? = null,
    /** null = member (unlimited, jangan tampilkan badge kuota di UI). */
    val remainingFreePresetUses: Int? = null,
)

class KernelManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val reader = KernelInfoReader()
    private val preferences = AetherXPreferences(application)
    private val history = TweakHistoryRepository(application)
    private val rewardGate = RewardGate(preferences, AetherXApp.rewardedAdManager)

    private val _state = MutableStateFlow(KernelManagerUiState())
    val state: StateFlow<KernelManagerUiState> = _state.asStateFlow()

    init {
        refresh()
        viewModelScope.launch { refreshRemainingFreeUses() }
        // Nilai bisa kembali sendiri saat uji coba 30 detik berakhir.
        viewModelScope.launch {
            KernelTrial.settled.collect {
                PrivilegeManager.getExecutorAwaitingConnection()?.let { reload(it) }
            }
        }
    }

    private suspend fun reload(executor: ShellExecutor) {
        val cores = reader.readCpuCores(executor)
        val gpu = reader.readGpuInfo(executor)
        _state.update { it.copy(cpuCores = cores, gpu = gpu, revision = it.revision + 1) }
    }

    /** Jalur bersama semua kontrol manual: tulis lewat uji coba, catat riwayat, baca ulang. */
    private fun apply(
        historyTitle: String,
        detail: String,
        errorText: () -> String,
        writes: List<KernelWrite>,
        activity: Activity?,
    ) {
        viewModelScope.launch {
            val executor = PrivilegeManager.getExecutorAwaitingConnection() ?: return@launch
            val report = KernelTrial.apply(getApplication(), executor, detail, writes)
            history.record(historyTitle, detail, report.success)
            if (!report.success) _state.update { it.copy(message = errorText()) }
            reload(executor)
            if (report.success) maybeShowAd(activity)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val executor = PrivilegeManager.getExecutorAwaitingConnection()
            if (executor == null) {
                _state.update { it.copy(loading = false, message = appString(R.string.kernel_manager_error_root_unavailable)) }
                return@launch
            }
            val cores = reader.readCpuCores(executor)
            val gpu = reader.readGpuInfo(executor)
            val version = reader.readKernelVersion(executor)
            _state.update {
                it.copy(
                    loading = false,
                    cpuCores = cores,
                    gpu = gpu,
                    kernelVersion = version,
                )
            }
        }
    }

    fun applyCoreFrequency(coreIndex: Int, minKhz: Int?, maxKhz: Int?, activity: Activity? = null) = apply(
        str(R.string.kernel_history_cpu),
        str(R.string.kernel_manager_frekuensi_core_diubah, coreIndex),
        { appString(R.string.kernel_manager_error_core_frequency, coreIndex) },
        KernelPresets.coreFrequency(coreIndex, minKhz, maxKhz),
        activity,
    )

    fun applyCoreGovernor(coreIndex: Int, governorName: String, activity: Activity? = null) = apply(
        str(R.string.kernel_history_cpu),
        str(R.string.kernel_manager_governor_core, coreIndex, governorName),
        { appString(R.string.kernel_manager_error_core_governor, coreIndex) },
        listOf(KernelPresets.coreGovernor(coreIndex, governorName)),
        activity,
    )

    fun applyGpuFrequency(minKhz: Int?, maxKhz: Int?, activity: Activity? = null) {
        val path = _state.value.gpu?.devfreqPath ?: return
        apply(
            str(R.string.kernel_history_gpu),
            str(R.string.kernel_manager_frekuensi_gpu_diubah),
            { appString(R.string.kernel_manager_error_gpu_frequency) },
            KernelPresets.gpuFrequency(path, minKhz, maxKhz),
            activity,
        )
    }

    fun applyGpuGovernor(governorName: String, activity: Activity? = null) {
        val path = _state.value.gpu?.devfreqPath ?: return
        apply(
            str(R.string.kernel_history_gpu),
            str(R.string.kernel_manager_governor_gpu, governorName),
            { appString(R.string.kernel_manager_error_gpu_governor) },
            listOf(KernelPresets.gpuGovernor(path, governorName)),
            activity,
        )
    }

    /**
     * Terapkan preset (Hemat Baterai/Seimbang/Performa) ke SEMUA core CPU
     * sekaligus + GPU (kalau tersedia), dalam satu aksi — dibuat supaya
     * pengguna awam tidak perlu memahami/mengatur slider index per-core
     * secara manual satu-satu. Governor & frekuensi target dipilih dari
     * daftar yang BENAR-BENAR didukung chipset (availableGovernors/
     * availableFrequenciesKhz), bukan nilai bebas — konsisten dengan
     * batasan yang sama dipakai kontrol manual di layar ini.
     */
    /**
     * v3.5 — RewardGate akhirnya benar-benar dipakai (sebelumnya
     * infrastrukturnya sudah ada penuh di RewardGate.kt/
     * UnityRewardedAdManager.kt tapi TIDAK ADA satupun pemanggilnya di
     * seluruh app). Preset Kernel Manager dipilih sebagai fitur pertama
     * yang di-gate karena paling "sekali klik, hasil langsung terasa" —
     * pas buat dijadiin insentif nonton iklan.
     *
     * User FREE dapat [PRESET_FREE_USES_PER_DAY] kali terap preset
     * gratis per hari (reset otomatis tiap hari lewat RewardQuotaState.
     * dateKey — lihat AetherXPreferences.getRewardQuota). Kalau kuota
     * habis, applyPreset TIDAK langsung jalan — malah set
     * pendingPresetRequiresAd supaya UI (KernelManagerSection) tampilkan
     * prompt "tonton iklan untuk +1". Member (isMembershipActive) selalu
     * RewardGateResult.Allowed, tidak pernah kena prompt ini sama sekali.
     */
    fun applyPreset(preset: KernelPreset, activity: Activity? = null) {
        viewModelScope.launch {
            val isMember = preferences.preferences.first().isMembershipActive
            when (rewardGate.checkAccess(PRESET_FEATURE_KEY, isMember, PRESET_FREE_USES_PER_DAY)) {
                RewardGateResult.RequiresAd -> {
                    _state.update { it.copy(pendingPresetRequiresAd = preset) }
                }
                RewardGateResult.Allowed -> {
                    performApplyPreset(preset, activity, isMember)
                }
            }
        }
    }

    /** Dipanggil dari tombol "Tonton Iklan" di prompt kuota habis. */
    fun watchAdForPendingPreset(activity: Activity) {
        val pending = _state.value.pendingPresetRequiresAd ?: return
        viewModelScope.launch {
            when (rewardGate.watchAdForCredit(PRESET_FEATURE_KEY, activity)) {
                RewardGate.WatchAdResult.CreditGranted -> {
                    _state.update { it.copy(pendingPresetRequiresAd = null) }
                    val isMember = preferences.preferences.first().isMembershipActive
                    performApplyPreset(pending, activity, isMember)
                }
                RewardGate.WatchAdResult.AdNotReady -> {
                    _state.update {
                        it.copy(message = appString(R.string.kernel_preset_ad_not_ready))
                    }
                }
                RewardGate.WatchAdResult.Cancelled -> {
                    // User batal di tengah nonton — biarkan prompt tetap
                    // terbuka, jangan konsumsi apapun, jangan tutup dialog.
                }
            }
        }
    }

    fun dismissPendingPresetPrompt() {
        _state.update { it.copy(pendingPresetRequiresAd = null) }
    }

    private suspend fun refreshRemainingFreeUses() {
        val isMember = preferences.preferences.first().isMembershipActive
        val remaining = if (isMember) {
            null
        } else {
            rewardGate.remainingFreeUses(PRESET_FEATURE_KEY, PRESET_FREE_USES_PER_DAY)
        }
        _state.update { it.copy(remainingFreePresetUses = remaining) }
    }

    private suspend fun performApplyPreset(preset: KernelPreset, activity: Activity?, isMember: Boolean) {
        val executor = PrivilegeManager.getExecutorAwaitingConnection() ?: return
        _state.update { it.copy(applyingPreset = preset) }

        val presetLabel = appString(presetLabelRes(preset))
        val writes = KernelPresets.writes(preset, _state.value.cpuCores, _state.value.gpu)
        val report = KernelTrial.apply(getApplication(), executor, presetLabel, writes)
        // Kuota gratis hanya terpakai kalau preset benar-benar mengubah sesuatu.
        if (report.anyAccepted) rewardGate.consumeUse(PRESET_FEATURE_KEY, isMember, PRESET_FREE_USES_PER_DAY)
        history.record(str(R.string.kernel_history_preset), presetLabel, report.success)
        reload(executor)
        _state.update {
            it.copy(
                applyingPreset = null,
                message = when {
                    report.success -> appString(R.string.kernel_manager_preset_applied, presetLabel)
                    report.anyAccepted ->
                        appString(R.string.kernel_manager_preset_partial, presetLabel, report.accepted.size, report.total)
                    else -> appString(R.string.kernel_manager_preset_failed, presetLabel)
                },
            )
        }
        refreshRemainingFreeUses()
        maybeShowAd(activity)
    }

    private fun presetLabelRes(preset: KernelPreset): Int = when (preset) {
        KernelPreset.BATTERY_SAVER -> R.string.kernel_preset_battery_saver
        KernelPreset.BALANCED -> R.string.kernel_preset_balanced
        KernelPreset.PERFORMANCE -> R.string.kernel_preset_performance
    }

    private suspend fun maybeShowAd(activity: Activity?) {
        if (activity == null) return
        val isMember = preferences.preferences.first().isMembershipActive
        AetherXApp.interstitialAdGate.maybeShow(activity, isMember = isMember)
    }

    private fun appString(resId: Int, vararg args: Any): String {
        val text = getApplication<Application>().getString(resId, *args)
        getApplication<Application>().showAetherToast(text)
        return text
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    companion object {
        private const val PRESET_FEATURE_KEY = com.aether.x.data.RewardFeatureKeys.KERNEL_PRESET
        const val PRESET_FREE_USES_PER_DAY = 3
    }
}
