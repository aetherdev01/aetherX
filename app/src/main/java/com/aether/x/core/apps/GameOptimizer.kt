package com.aether.x.core.apps

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.ImageBitmap
import com.aether.x.R
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class OptimizeStep { CHECK, COMPILE, VERIFY }

enum class OptimizeResult { SUCCESS, FAILED }

/** Angka langsung dari proses kompiler. */
data class CompilerLoad(val cores: Float?, val ramBytes: Long, val file: String?)

data class OptimizeState(
    val pkg: String,
    val label: String,
    val icon: ImageBitmap?,
    val startedAtMs: Long,
    val finishedAtMs: Long = 0,
    val step: OptimizeStep = OptimizeStep.CHECK,
    val result: OptimizeResult? = null,
    val apkCount: Int = 0,
    val apkBytes: Long = 0,
    val levelBefore: CompileLevel? = null,
    val levelAfter: CompileLevel? = null,
    val codeBytesBefore: Long = 0,
    val codeBytesAfter: Long = 0,
    val load: CompilerLoad? = null,
    @param:StringRes val error: Int? = null,
    val errorDetail: String = "",
    val sheetVisible: Boolean = true,
) {
    val running: Boolean get() = result == null
}

/**
 * Mengompilasi kode satu game dengan perintah resmi Android. Hidup di luar layar, jadi menutup sheet,
 * pindah tab, atau ganti bahasa tidak menghentikannya.
 */
object GameOptimizer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<OptimizeState?>(null)
    val state: StateFlow<OptimizeState?> = _state.asStateFlow()

    @Synchronized
    fun start(pkg: String, label: String, icon: ImageBitmap?) {
        if (_state.value?.running == true) return
        _state.value = OptimizeState(pkg, label, icon, SystemClock.elapsedRealtime())
        scope.launch {
            try {
                optimize(pkg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(R.string.optimize_error_failed, e.message.orEmpty())
            }
        }
    }

    fun show() = _state.update { it?.copy(sheetVisible = true) }

    /** Selama berjalan hanya disembunyikan; setelah selesai hasilnya dibuang. */
    fun dismiss() = _state.update { if (it?.running == true) it.copy(sheetVisible = false) else null }

    private suspend fun optimize(pkg: String) {
        // Shell sendiri: kompilasi bisa beberapa menit dan tidak boleh menahan perintah root layar lain.
        Shell.Builder.create().setFlags(Shell.FLAG_MOUNT_MASTER or Shell.FLAG_REDIRECT_STDERR).setTimeout(20).build().use { shell ->
            if (!shell.isRoot) return fail(R.string.optimize_error_root)
            fun sh(command: String): Shell.Result = shell.newJob().add(command).to(ArrayList()).exec()
            fun level() = DexoptReport.level(sh("dumpsys package $pkg").out)

            val apks = sh("pm path $pkg").out.mapNotNull { it.trim().removePrefix("package:").takeIf { p -> p.startsWith("/") } }
            val base = apks.firstOrNull { it.endsWith("/base.apk") } ?: apks.firstOrNull()
                ?: return fail(R.string.optimize_error_missing)
            val codeDir = base.substringBeforeLast('/') + "/oat"
            fun codeBytes() = sh("du -sk '$codeDir' 2>/dev/null").out.firstOrNull()
                ?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.toLongOrNull()?.times(1024) ?: 0L
            val apkBytes = sh("stat -c %s " + apks.joinToString(" ") { "'$it'" }).out.sumOf { it.trim().toLongOrNull() ?: 0L }
            val before = level()
            val codeBefore = codeBytes()
            _state.update {
                it?.copy(
                    step = OptimizeStep.COMPILE, apkCount = apks.size, apkBytes = apkBytes,
                    levelBefore = before, codeBytesBefore = codeBefore,
                )
            }

            val monitor = scope.launch { watchCompiler(pkg) }
            val compiled = try {
                sh("cmd package compile -m speed -f $pkg")
            } finally {
                monitor.cancel()
            }
            monitor.join()
            val output = compiled.out.map { it.trim() }.filter { it.isNotEmpty() }
            // Sebagian versi Android keluar dengan kode 0 walaupun menulis "Failure".
            if (!compiled.isSuccess || output.any { it.startsWith("Failure") || it.startsWith("Error") }) {
                return fail(R.string.optimize_error_failed, output.takeLast(3).joinToString("\n"))
            }

            _state.update { it?.copy(step = OptimizeStep.VERIFY, load = null) }
            val after = level()
            val codeAfter = codeBytes()
            _state.update { it?.copy(levelAfter = after, codeBytesAfter = codeAfter) }
            if (after != null && after != CompileLevel.FULL) return fail(R.string.optimize_error_not_full)
            finish(OptimizeResult.SUCCESS)
        }
    }

    private suspend fun CoroutineScope.watchCompiler(pkg: String) {
        val command = DexoptReport.probeCommand(pkg)
        var last: CompilerReading? = null
        var lastAt = 0L
        while (isActive) {
            val reading = DexoptReport.reading(Shell.cmd(command).exec().out)
            val now = SystemClock.elapsedRealtime()
            val load = reading?.let {
                CompilerLoad(DexoptReport.coresUsed(last, it, now - lastAt), it.ramKb * 1024, it.file)
            }
            // Perintah bisa selesai tepat saat pembacaan terakhir; jangan menulis angka basi ke tahap berikutnya.
            _state.update { if (it?.step == OptimizeStep.COMPILE && it.running) it.copy(load = load) else it }
            last = reading
            lastAt = now
            delay(1_000)
        }
    }

    private fun fail(@StringRes error: Int, detail: String = "") {
        _state.update { it?.copy(error = error, errorDetail = detail) }
        finish(OptimizeResult.FAILED)
    }

    private fun finish(result: OptimizeResult) =
        _state.update { it?.copy(result = result, load = null, finishedAtMs = SystemClock.elapsedRealtime()) }
}
