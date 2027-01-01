package com.aether.x.core.kernel

import com.aether.x.core.shell.ShellExecutor

data class RootModule(
    val id: String,
    val name: String,
    val version: String,
    val versionCode: Long,
    val author: String,
    val description: String,
    val enabled: Boolean,
    val pendingRemoval: Boolean,
    val pendingUpdate: Boolean,
    /** Alamat info versi terbaru dari pembuat modul; null bila tidak disediakan. */
    val updateJson: String?,
)

data class RootModuleList(val manager: String?, val modules: List<RootModule>)

/** Modul Magisk, KernelSU, dan APatch memakai folder dan berkas penanda yang sama. */
object RootModules {
    private const val DIR = "/data/adb/modules"
    private val ID = Regex("[A-Za-z][A-Za-z0-9._-]+")

    suspend fun list(executor: ShellExecutor): RootModuleList = parse(executor.exec(LIST).output)

    suspend fun setEnabled(executor: ShellExecutor, id: String, enabled: Boolean): Boolean =
        mark(executor, id, "disable", present = !enabled)

    suspend fun setRemoval(executor: ShellExecutor, id: String, remove: Boolean): Boolean =
        mark(executor, id, "remove", present = remove)

    private suspend fun mark(executor: ShellExecutor, id: String, marker: String, present: Boolean): Boolean {
        if (!ID.matches(id)) return false
        val file = "$DIR/$id/$marker"
        return executor.exec(
            "[ -d $DIR/$id ] && " + if (present) "touch $file && [ -f $file ]" else "rm -f $file && [ ! -f $file ]",
        ).success
    }

    internal fun parse(lines: List<String>): RootModuleList {
        var manager: String? = null
        val modules = mutableListOf<RootModule>()
        var id: String? = null
        var flags = ""
        val props = mutableMapOf<String, String>()
        fun flush() {
            val current = id ?: return
            modules += RootModule(
                id = current,
                name = props["name"].orEmpty().ifBlank { current },
                version = props["version"].orEmpty(),
                versionCode = props["versionCode"]?.toLongOrNull() ?: 0L,
                author = props["author"].orEmpty(),
                description = props["description"].orEmpty(),
                enabled = 'D' !in flags,
                pendingRemoval = 'R' in flags,
                pendingUpdate = 'U' in flags,
                updateJson = props["updateJson"]?.takeIf { it.startsWith("https://") },
            )
            props.clear()
        }
        lines.forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("##ROOT|") -> manager = line.removePrefix("##ROOT|").ifBlank { null }
                line.startsWith("##MOD|") -> {
                    flush()
                    val parts = line.split('|')
                    id = parts.getOrNull(1)?.takeIf(ID::matches)
                    flags = parts.getOrNull(2).orEmpty()
                }
                id != null && '=' in line -> props[line.substringBefore('=').trim()] = line.substringAfter('=').trim()
            }
        }
        flush()
        return RootModuleList(manager, modules.sortedBy { it.name.lowercase() })
    }

    internal val LIST = """
        if [ -d /data/adb/ksu ]; then echo '##ROOT|KernelSU'; elif [ -d /data/adb/ap ]; then echo '##ROOT|APatch'; elif [ -d /data/adb/magisk ]; then echo '##ROOT|Magisk'; fi
        for d in $DIR/*/; do
          d="@{d%/}"
          [ -f "@d/module.prop" ] || continue
          f=""
          [ -f "@d/disable" ] && f="@{f}D"
          [ -f "@d/remove" ] && f="@{f}R"
          [ -f "@d/update" ] && f="@{f}U"
          echo "##MOD|@{d##*/}|@f"
          grep -E '^(name|version|versionCode|author|description|updateJson)=' "@d/module.prop"
          echo
        done
    """.trimIndent().replace('@', '$')
}
