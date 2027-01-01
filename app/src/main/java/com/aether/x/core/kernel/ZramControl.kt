package com.aether.x.core.kernel

import com.aether.x.core.shell.ShellExecutor

enum class ZramResult { APPLIED, LOW_MEMORY, FAILED }

/** Mengubah ukuran/algoritma ZRAM. Setelan lama dipasang lagi kalau langkah mana pun gagal. */
object ZramControl {

    private val ALGORITHM = Regex("[a-z0-9_-]+")

    suspend fun apply(executor: ShellExecutor, bytes: Long, algorithm: String): ZramResult {
        if (bytes <= 0L || !ALGORITHM.matches(algorithm)) return ZramResult.FAILED
        val out = executor.exec(script(bytes, algorithm)).output
        return when {
            out.any { it.trim() == "AXZ_OK" } -> ZramResult.APPLIED
            out.any { it.trim() == "AXZ_LOWMEM" } -> ZramResult.LOW_MEMORY
            else -> ZramResult.FAILED
        }
    }

    // '@' menjadi '$' supaya skrip tetap terbaca.
    internal fun script(bytes: Long, algorithm: String): String = """
        (
        Z=/sys/block/zram0
        D=/dev/block/zram0; [ -e @D ] || D=/dev/zram0
        [ -e @Z/disksize ] && [ -e @D ] || exit 1
        algo() { v="@(cat @Z/comp_algorithm)"; case "@v" in *\[*\]*) v="@{v#*\[}"; v="@{v%%\]*}" ;; esac; echo "@v"; }
        oldsize="@(cat @Z/disksize)"; oldalgo="@(algo)"
        back="@(cat @Z/backing_dev 2>/dev/null)"
        if [ "@oldsize" = "$bytes" ] && [ "@oldalgo" = "$algorithm" ]; then echo AXZ_OK; exit 0; fi
        line="@(grep zram0 /proc/swaps)"
        prio="@(echo "@line" | awk '{print @5}')"
        used="@(echo "@line" | awk '{print @4}')"
        free="@(awk '/^MemAvailable/ {print @2}' /proc/meminfo)"
        # Isi swap harus muat kembali di RAM, dengan cadangan 300 MB.
        if [ "@{used:-0}" -gt 0 ] && [ "@(( @{used:-0} + 307200 ))" -gt "@{free:-0}" ]; then echo AXZ_LOWMEM; exit 1; fi
        up() {
          echo 1 > @Z/reset || return 1
          case "@back" in ""|none) ;; *) echo "@back" > @Z/backing_dev ;; esac
          echo "@2" > @Z/comp_algorithm
          echo "@1" > @Z/disksize || return 1
          [ "@(cat @Z/disksize)" -gt 0 ] || return 1
          mkswap @D >/dev/null || return 1
          case "@prio" in ""|-*) swapon @D ;; *) swapon -p "@prio" @D || swapon @D ;; esac
        }
        if [ -n "@line" ]; then swapoff @D || exit 1; fi
        if up $bytes $algorithm && [ "@(algo)" = "$algorithm" ]; then echo AXZ_OK; exit 0; fi
        swapoff @D
        [ "@oldsize" -gt 0 ] && up "@oldsize" "@oldalgo"
        exit 1
        ) 2>/dev/null
    """.trimIndent().replace('@', '$')
}
