package com.aether.x.core.kernel

import com.aether.x.core.shell.ShellExecutor

/** Satu tulisan ke node kernel (sysfs/procfs). */
data class KernelWrite(val path: String, val value: String)

data class KernelWriteReport(val accepted: List<KernelWrite>, val total: Int) {
    val success: Boolean get() = total > 0 && accepted.size == total
    val anyAccepted: Boolean get() = accepted.isNotEmpty()
}

/**
 * Satu-satunya jalur tulis untuk frekuensi, governor, dan Kernel Tools. Dipakai bersama oleh
 * kontrol manual, uji coba 30 detik, pemulihan setelah boot, dan profil otomatis.
 *
 * Setiap daftar ditulis dua kali: batas min/max saling bergantung, jadi tulisan yang ditolak
 * di putaran pertama (mis. max baru < min lama) biasanya diterima di putaran kedua.
 */
object KernelEngine {

    private val PATH = Regex("/(sys|proc)/[A-Za-z0-9_./:,@+-]+")
    private val VALUE = Regex("[A-Za-z0-9_.-]+( [A-Za-z0-9_.-]+)*")
    private const val MARK = "AXK|"

    fun isSafe(write: KernelWrite): Boolean =
        PATH.matches(write.path) && ".." !in write.path && VALUE.matches(write.value)

    /** `axr` membaca nilai aktif (isi kurung siku bila ada), `axw` menulis hanya jika berbeda. */
    internal const val FUNCTIONS =
        "axr() { v=\"\$(cat \"\$1\" 2>/dev/null)\"; " +
            "case \"\$v\" in *\\[*\\]*) v=\"\${v#*\\[}\"; v=\"\${v%%\\]*}\" ;; esac; echo \"\$v\"; }\n" +
            "axw() { [ -e \"\$1\" ] || return 1; [ \"\$(axr \"\$1\")\" = \"\$2\" ] && return 0; " +
            "{ echo \"\$2\" > \"\$1\"; } 2>/dev/null && return 0; " +
            "chmod u+w \"\$1\" 2>/dev/null; { echo \"\$2\" > \"\$1\"; } 2>/dev/null; }\n"

    internal fun script(writes: List<KernelWrite>): String =
        writes.joinToString("\n") { "axw \"${it.path}\" \"${it.value}\"" }

    suspend fun write(executor: ShellExecutor, writes: List<KernelWrite>): KernelWriteReport {
        val safe = writes.filter(::isSafe)
        if (safe.isEmpty()) return KernelWriteReport(emptyList(), writes.size)
        val command = buildString {
            append(FUNCTIONS)
            appendLine(script(safe))
            safe.forEachIndexed { i, w ->
                appendLine("axw \"${w.path}\" \"${w.value}\"; echo \"$MARK$i|\$?|\$(axr \"${w.path}\")\"")
            }
        }
        val rows = parseRows(executor.exec(command).output)
        val accepted = safe.filterIndexed { i, w ->
            val (code, now) = rows[i] ?: return@filterIndexed false
            // Kernel boleh membulatkan angka; teks (governor, scheduler, TCP) harus persis sama.
            code == "0" && (now == w.value || w.value.toLongOrNull() != null)
        }
        return KernelWriteReport(accepted, writes.size)
    }

    suspend fun read(executor: ShellExecutor, paths: Collection<String>): Map<String, String> {
        val safe = paths.distinct().filter { PATH.matches(it) && ".." !in it }
        if (safe.isEmpty()) return emptyMap()
        val command = FUNCTIONS + safe.withIndex().joinToString("\n") { (i, p) -> "echo \"$MARK$i|0|\$(axr \"$p\")\"" }
        val rows = parseRows(executor.exec(command).output)
        return buildMap {
            safe.forEachIndexed { i, p -> rows[i]?.second?.takeIf { it.isNotEmpty() }?.let { put(p, it) } }
        }
    }

    private fun parseRows(lines: List<String>): Map<Int, Pair<String, String>> = buildMap {
        lines.forEach { line ->
            val parts = line.takeIf { it.startsWith(MARK) }?.removePrefix(MARK)?.split('|', limit = 3) ?: return@forEach
            val index = parts[0].toIntOrNull() ?: return@forEach
            if (parts.size == 3) put(index, parts[1] to parts[2].trim())
        }
    }
}
