package com.aether.x.core.apps

/** Seberapa banyak kode aplikasi yang sudah dikompilasi, menurut Android sendiri. */
enum class CompileLevel { NONE, PARTIAL, FULL }

/** Satu pembacaan proses dex2oat. [cpuTicks] bertambah terus; selisihnya memberi pemakaian CPU. */
data class CompilerReading(val pid: Int, val cpuTicks: Long, val ramKb: Long, val file: String?)

/** Perintah dan pembaca keluarannya, tanpa ketergantungan Android supaya bisa diuji langsung. */
object DexoptReport {
    private val statusLine = Regex("""^\s+\w+: \[status=([\w-]+)]""")
    private val locationArg = Regex("""--(?:zip-location|dex-location|dex-file)=(\S+)""")

    /** Status base.apk dari `dumpsys package <pkg>`; null kalau formatnya tidak dikenali. */
    fun level(dump: List<String>): CompileLevel? {
        var inSection = false
        var inBase = false
        val found = mutableListOf<String>()
        for (line in dump) {
            when {
                line.startsWith("Dexopt state:") -> inSection = true
                !inSection -> Unit
                line.isNotBlank() && !line.first().isWhitespace() -> inSection = false
                "secondary dex" in line -> inBase = false
                line.trimStart().startsWith("path: ") -> inBase = line.trimEnd().endsWith("/base.apk")
                inBase -> statusLine.find(line)?.let { found += it.groupValues[1] }
            }
        }
        if (found.isEmpty()) return null
        return found.map(::levelOf).min()
    }

    private fun levelOf(filter: String) = when (filter) {
        "speed", "everything" -> CompileLevel.FULL
        "speed-profile", "space", "space-profile", "everything-profile" -> CompileLevel.PARTIAL
        else -> CompileLevel.NONE
    }

    /** Hanya kompiler yang sedang mengerjakan [pkg]; Android bisa mengompilasi aplikasi lain bersamaan. */
    fun probeCommand(pkg: String): String =
        "for p in \$(pidof dex2oat64 dex2oat32 dex2oat); do " +
            "a=\$(tr '\\0' ' ' < /proc/\$p/cmdline 2>/dev/null); " +
            "case \"\$a\" in *\"/$pkg-\"*) " +
            "s=\$(cut -d' ' -f14,15 /proc/\$p/stat 2>/dev/null); " +
            "m=\$(grep VmRSS /proc/\$p/status 2>/dev/null | tr -dc 0-9); " +
            "echo \"\$p \${s:-0 0} \${m:-0} \$a\";; esac; done; true"

    fun reading(lines: List<String>): CompilerReading? = lines.firstNotNullOfOrNull { line ->
        val parts = line.split(' ', limit = 5)
        if (parts.size < 5) return@firstNotNullOfOrNull null
        val pid = parts[0].toIntOrNull() ?: return@firstNotNullOfOrNull null
        CompilerReading(
            pid = pid,
            cpuTicks = (parts[1].toLongOrNull() ?: 0) + (parts[2].toLongOrNull() ?: 0),
            ramKb = parts[3].toLongOrNull() ?: 0,
            file = locationArg.find(parts[4])?.groupValues?.get(1)?.substringAfterLast('/'),
        )
    }

    /** Rata-rata inti CPU yang dipakai di antara dua pembacaan. Linux Android mencatat 100 tick per detik. */
    fun coresUsed(before: CompilerReading?, after: CompilerReading, elapsedMs: Long): Float? {
        if (before == null || before.pid != after.pid || elapsedMs <= 0) return null
        return ((after.cpuTicks - before.cpuTicks) * 10f / elapsedMs).coerceAtLeast(0f)
    }
}
