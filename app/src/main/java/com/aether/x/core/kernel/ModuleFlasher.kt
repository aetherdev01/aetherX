package com.aether.x.core.kernel

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.StringRes
import com.aether.x.AetherXApp
import com.aether.x.R
import com.topjohnwu.superuser.CallbackList
import com.topjohnwu.superuser.Shell
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class FlashPhase { CHECKING, DOWNLOADING, READY, RUNNING, SUCCESS, FAILED }

data class ZipModule(val id: String, val name: String, val version: String, val author: String, val description: String)

data class FlashState(
    val phase: FlashPhase,
    val module: ZipModule? = null,
    val lines: List<String> = emptyList(),
    @StringRes val error: Int? = null,
    /** Nama yang ditampilkan sebelum isi .zip terbaca. */
    val title: String = "",
    /** Kemajuan unduhan 0..1, atau null bila ukurannya tidak diketahui. */
    val progress: Float? = null,
    val installedVersion: String? = null,
    val changelog: String? = null,
    val startedAtMs: Long = 0L,
    val finishedAtMs: Long = 0L,
) {
    val busy: Boolean get() = phase != FlashPhase.READY && phase != FlashPhase.SUCCESS && phase != FlashPhase.FAILED
}

/**
 * Memasang modul .zip lewat pemasang bawaan Magisk, KernelSU, atau APatch. AetherX hanya memanggil
 * perintahnya dan meneruskan keluaran (`echo`, `ui_print`, pesan error) baris demi baris.
 *
 * Berjalan di scope aplikasi, jadi pemasangan tidak terputus saat pengguna pindah halaman.
 */
object ModuleFlasher {

    private const val MAX_LINES = 3_000
    private const val MAX_PROP_CHARS = 16_384
    private const val NO_INSTALLER = 127
    private val ANSI = Regex("\u001B\\[[0-9;?]*[A-Za-z]")

    private val _state = MutableStateFlow<FlashState?>(null)
    val state: StateFlow<FlashState?> = _state.asStateFlow()

    val busy: Boolean get() = _state.value?.busy == true

    /** Salin berkas pilihan pengguna ke cache, lalu baca identitas modulnya. */
    fun open(context: Context, uri: Uri) {
        if (busy) return
        _state.value = FlashState(FlashPhase.CHECKING)
        val app = context.applicationContext
        AetherXApp.launchInAppScope {
            val zip = zipFile(app)
            val copied = runCatching {
                app.contentResolver.openInputStream(uri)!!.use { input ->
                    zip.outputStream().use { input.copyTo(it) }
                }
            }.isSuccess
            val module = if (copied) readModule(zip) else null
            if (module == null) zip.delete()
            _state.value = when {
                !copied -> FlashState(FlashPhase.FAILED, error = R.string.flash_error_read)
                module == null -> FlashState(FlashPhase.FAILED, error = R.string.flash_error_not_module)
                else -> FlashState(FlashPhase.READY, module)
            }
        }
    }

    private val downloadToken = AtomicInteger()

    /** Unduh pembaruan modul, lalu tampilkan konfirmasi yang sama seperti memilih .zip sendiri. */
    fun downloadUpdate(context: Context, installed: RootModule, update: ModuleUpdate) {
        if (busy) return
        val token = downloadToken.incrementAndGet()
        val base = FlashState(FlashPhase.DOWNLOADING, title = installed.name, installedVersion = installed.version)
        _state.value = base
        val app = context.applicationContext
        AetherXApp.launchInAppScope {
            // Berkas sendiri per unduhan: unduhan yang dibatalkan tidak bisa menimpa yang baru.
            val part = File(app.cacheDir, "flash_download_$token.zip")
            val active = { downloadToken.get() == token }
            val downloaded = ModuleUpdates.download(update.zipUrl, part, active) { progress ->
                _state.update { if (active() && it?.phase == FlashPhase.DOWNLOADING) it.copy(progress = progress) else it }
            }
            val module = if (downloaded) readModule(part) else null
            val changelog = if (module?.id == installed.id) ModuleUpdates.changelog(update) else null
            val error = when {
                !downloaded -> R.string.flash_error_download
                module == null -> R.string.flash_error_not_module
                module.id != installed.id -> R.string.flash_error_wrong_module
                else -> null
            }
            if (active()) {
                val zip = zipFile(app)
                zip.delete()
                _state.value = when {
                    error != null -> FlashState(FlashPhase.FAILED, error = error)
                    !part.renameTo(zip) -> FlashState(FlashPhase.FAILED, error = R.string.flash_error_read)
                    else -> base.copy(phase = FlashPhase.READY, module = module, changelog = changelog)
                }
            }
            part.delete()
        }
    }

    fun install(context: Context) {
        val ready = _state.value?.takeIf { it.phase == FlashPhase.READY } ?: return
        if (!_state.compareAndSet(ready, ready.copy(phase = FlashPhase.RUNNING, startedAtMs = SystemClock.elapsedRealtime()))) return
        val zip = zipFile(context.applicationContext)
        AetherXApp.launchInAppScope {
            val code = runCatching { run(zip) }.getOrNull()
            zip.delete()
            _state.update {
                it?.copy(
                    finishedAtMs = SystemClock.elapsedRealtime(),
                    phase = if (code == 0) FlashPhase.SUCCESS else FlashPhase.FAILED,
                    error = when (code) {
                        0 -> null
                        null -> R.string.flash_error_root
                        NO_INSTALLER -> R.string.flash_error_no_installer
                        else -> R.string.flash_error_failed
                    },
                )
            }
        }
    }

    /** Tutup hasil, atau batalkan unduhan dan konfirmasi. Tidak berlaku selama pemasangan berjalan. */
    fun close(context: Context) {
        if (busy && _state.value?.phase != FlashPhase.DOWNLOADING) return
        downloadToken.incrementAndGet()
        zipFile(context.applicationContext).delete()
        _state.value = null
    }

    /**
     * Memakai shell root sendiri: pemasangan bisa lama, dan skrip modul tidak boleh menahan atau
     * ikut membaca perintah di shell utama. @return kode keluar, atau null tanpa akses root.
     */
    private fun run(zip: File): Int? {
        val shell = Shell.Builder.create().setFlags(Shell.FLAG_MOUNT_MASTER).setTimeout(20).build()
        return shell.use {
            if (!it.isRoot) return@use null
            // Dipanggil langsung di thread pembaca, jadi urutan baris sama dengan aslinya.
            val console = object : CallbackList<String>(Runnable::run) {
                override fun onAddElement(line: String?) = append(line.orEmpty())
            }
            it.newJob().add(installScript(zip.absolutePath)).to(console).exec().code
        }
    }

    private fun append(raw: String) {
        val line = clean(raw)
        _state.update { it?.copy(lines = (it.lines + line).takeLast(MAX_LINES)) }
    }

    /** Buang kode warna, dan untuk baris progres ber-`\r` ambil keadaan terakhirnya. */
    internal fun clean(raw: String): String =
        raw.replace(ANSI, "").trimEnd('\r').substringAfterLast('\r').replace("\t", "    ")

    private fun zipFile(context: Context) = File(context.cacheDir, "flash_module.zip")

    private fun readModule(zip: File): ZipModule? = runCatching {
        ZipFile(zip).use { file ->
            val entry = file.getEntry("module.prop") ?: return@use null
            val buffer = CharArray(MAX_PROP_CHARS)
            val size = file.getInputStream(entry).bufferedReader().use { reader ->
                var total = 0
                while (total < buffer.size) {
                    val read = reader.read(buffer, total, buffer.size - total)
                    if (read < 0) break
                    total += read
                }
                total
            }
            val props = String(buffer, 0, size).lineSequence().filter { '=' in it }
                .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
            val id = props["id"].orEmpty().ifBlank { return@use null }
            ZipModule(
                id = id,
                name = props["name"].orEmpty().ifBlank { id },
                version = props["version"].orEmpty(),
                author = props["author"].orEmpty(),
                description = props["description"].orEmpty(),
            )
        }
    }.getOrNull()

    /**
     * Root yang sedang aktif (`su -v`) didahulukan, karena sisa folder root lama bisa masih ada.
     * Dijalankan di subshell supaya `exit` tidak menutup shell.
     */
    internal fun installScript(path: String): String = """
        (
        Z='$path'
        M="@(command -v magisk)"
        for p in /debug_ramdisk/magisk /sbin/magisk /data/adb/magisk/magisk; do [ -z "@M" ] && [ -x "@p" ] && M="@p"; done
        K="@(command -v ksud)"
        for p in /data/adb/ksud /data/adb/ksu/bin/ksud; do [ -z "@K" ] && [ -x "@p" ] && K="@p"; done
        A="@(command -v apd)"
        for p in /data/adb/apd /data/adb/ap/bin/apd; do [ -z "@A" ] && [ -x "@p" ] && A="@p"; done
        R=""
        case "@(su -v 2>/dev/null)" in
          *MAGISK*) [ -n "@M" ] && R=magisk ;;
          *KernelSU*) [ -n "@K" ] && R=ksu ;;
          *APatch*) [ -n "@A" ] && R=apatch ;;
        esac
        if [ -z "@R" ]; then
          if [ -n "@K" ]; then R=ksu; elif [ -n "@A" ]; then R=apatch; elif [ -n "@M" ]; then R=magisk; fi
        fi
        case "@R" in
          magisk) "@M" --install-module "@Z" ;;
          ksu) "@K" module install "@Z" ;;
          apatch) "@A" module install "@Z" ;;
          *) exit $NO_INSTALLER ;;
        esac
        ) </dev/null 2>&1
    """.trimIndent().replace('@', '$')
}
