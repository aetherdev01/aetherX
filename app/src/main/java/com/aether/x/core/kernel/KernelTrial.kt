package com.aether.x.core.kernel

import android.content.Context
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.core.shell.ShellExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class KernelTrialState(val label: String, val secondsLeft: Int)

/**
 * Uji coba 30 detik: nilai baru langsung aktif, lalu kembali sendiri kalau tidak dipertahankan.
 *
 * Hitung mundur di aplikasi didampingi penjaga di shell root, jadi nilai lama tetap kembali
 * walau aplikasi macet atau ditutup sistem. Kalau kernel sendiri yang crash, reboot sudah
 * mengembalikan nilainya.
 */
object KernelTrial {
    const val SECONDS = 30
    private const val WATCHDOG_SECONDS = SECONDS + 10
    private const val DIR = "/data/local/tmp/.aetherx"
    private const val TOKEN = "$DIR/trial"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var timer: Job? = null
    private val previous = LinkedHashMap<String, String>()
    private val pending = LinkedHashMap<String, String>()

    private val _state = MutableStateFlow<KernelTrialState?>(null)
    val state: StateFlow<KernelTrialState?> = _state.asStateFlow()
    val active: Boolean get() = _state.value != null

    /** true = dipertahankan, false = dikembalikan. Dipakai layar untuk membaca ulang nilai. */
    private val _settled = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
    val settled: SharedFlow<Boolean> = _settled.asSharedFlow()

    suspend fun apply(
        context: Context,
        executor: ShellExecutor,
        label: String,
        writes: List<KernelWrite>,
    ): KernelWriteReport = withContext(NonCancellable) { mutex.withLock {
        val store = KernelConfigStore.get(context)
        if (!store.config.value.trialEnabled && pending.isEmpty()) {
            return@withLock KernelEngine.write(executor, writes).also { store.remember(it.accepted) }
        }
        timer?.cancel()
        // Perubahan beruntun digabung: nilai asal yang dipakai tetap nilai sebelum uji coba dimulai.
        KernelEngine.read(executor, writes.map { it.path }.filter { it !in previous })
            .forEach { (path, value) -> previous[path] = value }
        arm(executor)
        val report = KernelEngine.write(executor, writes)
        report.accepted.forEach { pending[it.path] = it.value }
        if (pending.isEmpty()) {
            restore(executor)
            clear()
            return@withLock report
        }
        timer = scope.launch {
            for (left in SECONDS downTo 1) {
                _state.value = KernelTrialState(label, left)
                delay(1_000L)
            }
            // Di scope luar: settle() membatalkan timer ini dan tidak boleh ikut batal.
            scope.launch { settle(context, keep = false) }
        }
        report
    } }

    fun keep(context: Context, onKept: () -> Unit = {}) {
        scope.launch {
            settle(context, keep = true)
            withContext(Dispatchers.Main) { onKept() }
        }
    }

    fun revert(context: Context) {
        scope.launch { settle(context, keep = false) }
    }

    private suspend fun settle(context: Context, keep: Boolean) = mutex.withLock {
        if (pending.isEmpty()) return@withLock
        timer?.cancel()
        val executor = PrivilegeManager.getExecutorAwaitingConnection()
        if (keep) {
            executor?.exec("rm -f $TOKEN")
            KernelConfigStore.get(context).remember(pending.map { KernelWrite(it.key, it.value) })
        } else if (executor != null) {
            restore(executor)
        }
        clear()
        _settled.tryEmit(keep)
    }

    private suspend fun restore(executor: ShellExecutor) {
        KernelEngine.write(executor, previousWrites())
        executor.exec("rm -f $TOKEN")
    }

    private fun clear() {
        previous.clear()
        pending.clear()
        _state.value = null
    }

    private fun previousWrites() =
        previous.map { KernelWrite(it.key, it.value) }.filter(KernelEngine::isSafe)

    private suspend fun arm(executor: ShellExecutor) {
        executor.exec(watchdogScript(previousWrites(), System.nanoTime().toString()))
    }

    /** Path dan nilai sudah disaring [KernelEngine.isSafe], jadi aman di dalam kutip tunggal. */
    internal fun watchdogScript(writes: List<KernelWrite>, token: String): String {
        val restore = KernelEngine.script(writes)
        val body = "sleep $WATCHDOG_SECONDS\n[ \"\$(cat $TOKEN 2>/dev/null)\" = \"$token\" ] || exit 0\n" +
            "rm -f $TOKEN\n" + KernelEngine.FUNCTIONS + restore + "\n" + restore
        return "mkdir -p $DIR; chown 0:0 $DIR; chmod 700 $DIR; echo $token > $TOKEN\n" +
            "AXS=\"\$(command -v setsid || command -v nohup)\"\n" +
            "\$AXS sh -c '$body' >/dev/null 2>&1 </dev/null &"
    }
}
