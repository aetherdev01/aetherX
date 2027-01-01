package com.aether.x.ui.tweak

import com.aether.x.core.kernel.ZramResult
import com.aether.x.core.kernel.ZramControl
import com.aether.x.core.kernel.KernelWrite
import com.aether.x.core.kernel.KernelTrial
import com.aether.x.core.kernel.KernelConfigStore
import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.x.AetherXApp
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.data.AetherXPreferences
import com.aether.x.ui.components.showAetherToast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.aether.x.core.locale.str
import com.aether.x.R

data class BlockDeviceInfo(
    val name: String,
    val currentScheduler: String?,
    val availableSchedulers: List<String>,
    val readAheadKb: Int?,
)

data class KernelToolsUiState(
    val loading: Boolean = true,
    val rootAvailable: Boolean = true,
    val blockDevices: List<BlockDeviceInfo> = emptyList(),
    val tcpCurrent: String? = null,
    val tcpAvailable: List<String> = emptyList(),
    val swappiness: Int? = null,
    val vfsCachePressure: Int? = null,
    val zramSizeBytes: Long? = null,
    val zramAlgorithm: String? = null,
    val zramAlgorithms: List<String> = emptyList(),
    val ramBytes: Long = 0L,
    val zramBusy: Boolean = false,
    val zramMessage: String? = null,
)

/**
 * v3.6 — Advanced -> Kernel Tools (khusus Root). Melengkapi Kernel Manager
 * (CPU/GPU) dengan tunable kernel lain yang umum dipakai: I/O scheduler +
 * read-ahead per blok, TCP congestion control, swappiness, vfs_cache_pressure,
 * serta ukuran dan algoritma ZRAM.
 *
 * Semua nilai yang ditulis divalidasi terhadap daftar yang DIBACA dari kernel
 * (atau rentang angka tetap) sebelum disusun menjadi perintah shell, jadi
 * tidak ada teks bebas dari UI yang masuk ke shell.
 */
class KernelToolsViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = AetherXPreferences(application)

    private val _state = MutableStateFlow(KernelToolsUiState())
    val state: StateFlow<KernelToolsUiState> = _state.asStateFlow()

    init {
        refresh()
        viewModelScope.launch { KernelTrial.settled.collect { refresh(silent = true) } }
    }

    fun refresh() = refresh(silent = false)

    private fun refresh(silent: Boolean) {
        viewModelScope.launch {
            if (!silent) _state.update { it.copy(loading = true) }
            val executor = PrivilegeManager.getExecutorAwaitingConnection()
            if (executor == null) {
                _state.update { it.copy(loading = false, rootAvailable = false) }
                return@launch
            }
            _state.value = parse(executor.exec(READ_SCRIPT).output)
        }
    }

    fun setScheduler(device: String, scheduler: String, activity: Activity? = null) {
        val dev = _state.value.blockDevices.firstOrNull { it.name == device } ?: return
        if (scheduler !in dev.availableSchedulers) return
        write(KernelWrite("/sys/block/${dev.name}/queue/scheduler", scheduler), str(R.string.kernel_tools_i_o_scheduler, dev.name), activity)
    }

    fun setReadAhead(device: String, kb: Int, activity: Activity? = null) {
        val dev = _state.value.blockDevices.firstOrNull { it.name == device } ?: return
        if (kb !in 0..8192) return
        write(KernelWrite("/sys/block/${dev.name}/queue/read_ahead_kb", "$kb"), "Read-ahead ${dev.name}", activity)
    }

    fun setTcp(algorithm: String, activity: Activity? = null) {
        if (algorithm !in _state.value.tcpAvailable) return
        write(KernelWrite("/proc/sys/net/ipv4/tcp_congestion_control", algorithm), str(R.string.kernel_tools_tcp_congestion), activity)
    }

    fun setSwappiness(value: Int, activity: Activity? = null) {
        if (value !in 0..200) return
        write(KernelWrite("/proc/sys/vm/swappiness", "$value"), "Swappiness", activity)
    }

    fun setVfsCachePressure(value: Int, activity: Activity? = null) {
        if (value !in 1..500) return
        write(KernelWrite("/proc/sys/vm/vfs_cache_pressure", "$value"), "VFS cache pressure", activity)
    }

    private fun write(change: KernelWrite, label: String, activity: Activity?) {
        viewModelScope.launch {
            val executor = PrivilegeManager.getExecutorAwaitingConnection() ?: return@launch
            val app = getApplication<Application>()
            val result = KernelTrial.apply(app, executor, label, listOf(change))
            if (result.success) {
                app.showAetherToast(str(R.string.kernel_tools_diterapkan, label))
            } else {
                app.showAetherToast(str(R.string.kernel_tools_gagal_menerapkan, label))
            }
            // Baca ulang supaya UI menampilkan nilai yang BENAR-BENAR tersimpan
            // (kernel boleh menolak atau membulatkan nilai).
            _state.value = parse(executor.exec(READ_SCRIPT).output)
            if (result.success && activity != null) {
                val isMember = preferences.preferences.first().isMembershipActive
                AetherXApp.interstitialAdGate.maybeShow(activity, isMember = isMember)
            }
        }
    }

    /** Berjalan di scope aplikasi: swap yang sedang dilepas tidak boleh ditinggal di tengah jalan. */
    fun setZram(bytes: Long, algorithm: String) {
        if (_state.value.zramBusy || algorithm !in _state.value.zramAlgorithms) return
        _state.update { it.copy(zramBusy = true, zramMessage = null) }
        AetherXApp.launchInAppScope {
            val executor = PrivilegeManager.getExecutorAwaitingConnection()
            val result = executor?.let { ZramControl.apply(it, bytes, algorithm) } ?: ZramResult.FAILED
            if (result == ZramResult.APPLIED) {
                KernelConfigStore.get(getApplication()).update { it.copy(zramBytes = bytes, zramAlgorithm = algorithm) }
            }
            val message = str(
                when (result) {
                    ZramResult.APPLIED -> R.string.zram_applied
                    ZramResult.LOW_MEMORY -> R.string.zram_low_memory
                    ZramResult.FAILED -> R.string.zram_failed
                },
            )
            val fresh = executor?.let { parse(it.exec(READ_SCRIPT).output) } ?: _state.value
            _state.value = fresh.copy(zramBusy = false, zramMessage = message)
        }
    }

    private fun parse(lines: List<String>): KernelToolsUiState {
        var section = ""
        val blk = mutableListOf<BlockDeviceInfo>()
        val tcp = mutableListOf<String>()
        val vm = mutableListOf<String>()
        val zram = mutableListOf<String>()
        var ramBytes = 0L

        for (raw in lines) {
            val line = raw.trim()
            if (line.startsWith("##")) {
                section = line
                continue
            }
            if (line.isEmpty()) continue
            when (section) {
                "##BLK" -> {
                    val parts = line.split("|")
                    if (parts.size >= 2) {
                        val schedText = parts[1]
                        val current = Regex("\\[([^\\]]+)]").find(schedText)?.groupValues?.get(1)
                        val available = schedText.replace("[", "").replace("]", "")
                            .split(Regex("\\s+")).filter { it.isNotBlank() }
                        blk += BlockDeviceInfo(
                            name = parts[0],
                            currentScheduler = current,
                            availableSchedulers = available,
                            readAheadKb = parts.getOrNull(2)?.trim()?.toIntOrNull(),
                        )
                    }
                }
                "##TCP" -> tcp += line
                "##VM" -> vm += line
                "##ZRAM" -> zram += line
                "##RAM" -> ramBytes = (line.toLongOrNull() ?: 0L) * 1024L
            }
        }

        val algo = zram.getOrNull(1)?.let { text ->
            Regex("\\[([^\\]]+)]").find(text)?.groupValues?.get(1) ?: text
        }
        return KernelToolsUiState(
            loading = false,
            rootAvailable = true,
            blockDevices = blk,
            tcpCurrent = tcp.getOrNull(0),
            tcpAvailable = tcp.getOrNull(1)?.split(Regex("\\s+"))?.filter { it.isNotBlank() }.orEmpty(),
            swappiness = vm.getOrNull(0)?.toIntOrNull(),
            vfsCachePressure = vm.getOrNull(1)?.toIntOrNull(),
            zramSizeBytes = zram.getOrNull(0)?.toLongOrNull()?.takeIf { it > 0L },
            zramAlgorithm = algo,
            zramAlgorithms = zram.getOrNull(1)?.replace("[", "")?.replace("]", "")
                ?.split(Regex("\\s+"))?.filter { it.isNotBlank() }.orEmpty(),
            ramBytes = ramBytes,
        )
    }

    private companion object {
        // '@' diganti jadi '$' supaya skrip shell tidak perlu escape di string Kotlin.
        val READ_SCRIPT: String = """
            echo '##BLK'
            for d in /sys/block/*; do
              n=@(basename @d)
              case @n in loop*|ram*|zram*|dm-*) continue;; esac
              if [ -r @d/queue/scheduler ]; then
                echo "@n|@(cat @d/queue/scheduler)|@(cat @d/queue/read_ahead_kb 2>/dev/null)"
              fi
            done
            echo '##TCP'
            cat /proc/sys/net/ipv4/tcp_congestion_control 2>/dev/null
            cat /proc/sys/net/ipv4/tcp_available_congestion_control 2>/dev/null
            echo '##VM'
            cat /proc/sys/vm/swappiness 2>/dev/null
            cat /proc/sys/vm/vfs_cache_pressure 2>/dev/null
            echo '##ZRAM'
            cat /sys/block/zram0/disksize 2>/dev/null
            cat /sys/block/zram0/comp_algorithm 2>/dev/null
            echo '##RAM'
            awk '/^MemTotal/ {print @2}' /proc/meminfo
        """.trimIndent().replace('@', '$')
    }
}
