package com.aether.x.data

import com.aether.x.core.shell.ShellExecutor
import com.aether.x.core.shell.ShellResult

enum class CpuGovernor(val sysfsName: String?) {
    SCHEDUTIL("schedutil"),
    PERFORMANCE("performance"),
    ONDEMAND("ondemand"),
    POWERSAVE("powersave"),
    UNIVERSAL(null),
}

/** Kecepatan animasi sistem; [scale] null berarti setelan asli perangkat. */
enum class AnimationSpeed(val scale: String?) { DEFAULT(null), FAST("0.5"), FASTER("0.25"), OFF("0") }

/**
 * Tweak sakelar sederhana. Yang aktif disimpan sebagai daftar [id], jadi menambah tweak cukup di
 * sini, di [TweakRepository.applyExtra], dan di daftar tampilannya.
 * [volatile] = nilainya hilang saat HP dimulai ulang, jadi perlu dipasang lagi.
 */
enum class ExtraTweak(val id: String, val volatile: Boolean) {
    APP_BOOST("app_boost", true),
    BACKGROUND_CORES("background_cores", true),
    NETWORK("network", true),
    LIGHT_STORAGE("light_storage", true),
    WIFI_SCAN("wifi_scan", false),
    PHANTOM_PROCESS("phantom_process", false),
    READ_AHEAD("read_ahead", true),
    APP_FREEZER("app_freezer", false),
    NO_BLUR("no_blur", false),
    TCP_BBR("tcp_bbr", true),
    MOBILE_DATA_IDLE("mobile_data_idle", false),
}

/**
 * Mesin tweak root.
 *
 * Aturan yang dipegang semua tweak di sini:
 *  1. Nilai asli disimpan sebelum tulisan pertama, lalu dipulihkan saat tweak dimatikan
 *     (bukan ditebak dengan nilai bawaan umum). Nilai kernel dibuang setelah reboot karena
 *     kernel sudah kembali ke setelan pabrik; nilai Settings Android bertahan.
 *  2. Setiap tulisan dibaca ulang. Tweak hanya dianggap berhasil bila minimal satu target
 *     benar-benar memegang nilai baru.
 */
class TweakRepository {

    private suspend fun ShellExecutor.runTweak(body: String): ShellResult {
        val result = exec(PRELUDE + "\n" + body.trimIndent() + "\necho \"AETHERX_RESULT=\$OK:\$BAD\"")
        val (ok, bad) = result.output
            .lastOrNull { it.startsWith("AETHERX_RESULT=") }
            ?.substringAfter('=')
            ?.split(':')
            ?.map { it.trim().toIntOrNull() ?: 0 }
            ?.takeIf { it.size == 2 }
            ?: return result.copy(success = false)
        // Mematikan tweak yang memang belum mengubah apa pun (OK=0, BAD=0) ditandai lewat `nothing`.
        return result.copy(success = ok > 0 || (bad == 0 && result.output.any { it == "AETHERX_NOTHING" }))
    }

    /** Pulihkan setelan dari tweak yang fiturnya sudah dihapus (kecepatan pointer, kunci orientasi). */
    suspend fun restoreRemovedTweaks(executor: ShellExecutor, removed: AetherXPreferences.RemovedTweaks): ShellResult =
        executor.runTweak(
            buildList {
                if (removed.pointerSpeed) add("sback system pointer_speed 0")
                if (removed.rotationLock) add("sback system accelerometer_rotation 1")
            }.joinToString("\n"),
        )

    suspend fun applyTouchBoost(executor: ShellExecutor, enabled: Boolean): ShellResult =
        executor.runTweak(
            if (enabled) {
                """
                for n in $TOUCH_NODES; do [ -e "${'$'}n" ] && put "${'$'}n" 1; done
                sput secure touch_sensitivity_enable 1
                """
            } else {
                """
                for n in $TOUCH_NODES; do [ -e "${'$'}n" ] && back "${'$'}n"; done
                sback secure touch_sensitivity_enable 0
                """
            },
        )

    suspend fun applyRefreshRate(executor: ShellExecutor, enabled: Boolean, maxHz: Float): ShellResult =
        executor.runTweak(
            if (enabled) {
                """
                sput system peak_refresh_rate $maxHz
                sput system min_refresh_rate $maxHz
                # Kunci tambahan milik beberapa vendor; hanya disentuh kalau memang dipakai ROM.
                for k in user_refresh_rate miui_refresh_rate; do
                  [ "${'$'}(settings get secure ${'$'}k 2>/dev/null)" != "null" ] && sput secure ${'$'}k ${maxHz.toInt()}
                done
                """
            } else {
                """
                sback system peak_refresh_rate null
                sback system min_refresh_rate null
                for k in user_refresh_rate miui_refresh_rate; do sknown secure ${'$'}k && sback secure ${'$'}k null; done
                """
            },
        )

    suspend fun applyGameMode(executor: ShellExecutor, enabled: Boolean): ShellResult {
        val primary = executor.exec("cmd notification set_dnd ${if (enabled) "priority" else "off"}")
        if (primary.success) return primary
        // 1 = hanya prioritas, 0 = mati.
        return executor.exec("settings put global zen_mode ${if (enabled) 1 else 0}")
    }

    suspend fun applyCpuGovernor(executor: ShellExecutor, governor: CpuGovernor): ShellResult {
        val name = governor.sysfsName
        return executor.runTweak(
            if (name != null) {
                """
                for g in $CPU_GOVERNORS; do
                  [ -e "${'$'}g" ] || continue
                  pick "${'$'}g" "${'$'}(cat "${'$'}{g%/*}/scaling_available_governors" 2>/dev/null)" $name
                done
                """
            } else {
                """
                for g in $CPU_GOVERNORS; do
                  [ -e "${'$'}g" ] || continue
                  if known "${'$'}g"; then back "${'$'}g"; continue; fi
                  case "${'$'}(rd "${'$'}g")" in
                    performance|powersave)
                      pick "${'$'}g" "${'$'}(cat "${'$'}{g%/*}/scaling_available_governors" 2>/dev/null)" walt schedutil interactive ondemand conservative ;;
                    *) nothing ;;
                  esac
                done
                """
            },
        )
    }

    suspend fun applyRamPriority(executor: ShellExecutor, enabled: Boolean): ShellResult =
        executor.runTweak(
            if (enabled) "put /proc/sys/vm/swappiness 10" else "back /proc/sys/vm/swappiness",
        )

    suspend fun applyThermalThrottleOverride(executor: ShellExecutor, enabled: Boolean): ShellResult =
        executor.runTweak(
            if (enabled) {
                """
                for z in /sys/class/thermal/thermal_zone*; do
                  # Batas suhu baterai dan pengisian daya tidak pernah diubah.
                  case "${'$'}(cat "${'$'}z/type" 2>/dev/null)" in *batt*|*Batt*|*BATT*|*chg*|*charg*|*usb*) continue ;; esac
                  t="${'$'}z/trip_point_0_temp"
                  [ -e "${'$'}t" ] || continue
                  cur="${'$'}(rd "${'$'}t")"
                  [ "${'$'}cur" -gt 1000 ] 2>/dev/null && [ "${'$'}cur" -lt 90000 ] && put "${'$'}t" 90000
                done
                """
            } else {
                "for t in /sys/class/thermal/thermal_zone*/trip_point_0_temp; do back \"\$t\"; done"
            },
        )

    suspend fun applyGpuPerformanceMode(executor: ShellExecutor, enabled: Boolean): ShellResult =
        executor.runTweak(
            if (enabled) {
                """
                for g in $GPU_GOVERNORS; do
                  [ -e "${'$'}g" ] && pick "${'$'}g" "${'$'}(cat "${'$'}{g%/*}/available_governors" 2>/dev/null)" performance
                done
                for g in /sys/class/misc/mali0/device/dvfs_governor; do
                  [ -e "${'$'}g" ] && put "${'$'}g" performance
                done
                if [ -e $GED_BOUND ] && [ -r /proc/gpufreq/gpufreq_opp_freq ]; then
                  max="${'$'}(grep -o 'freq = [0-9]*' /proc/gpufreq/gpufreq_opp_freq | head -n1 | grep -o '[0-9]*')"
                  [ -n "${'$'}max" ] && put $GED_BOUND "${'$'}max"
                fi
                """
            } else {
                """
                for g in $GPU_GOVERNORS /sys/class/misc/mali0/device/dvfs_governor $GED_BOUND; do back "${'$'}g"; done
                """
            },
        )

    /** Menaikkan prioritas thread render milik game. SurfaceFlinger sudah real-time, jadi tidak disentuh. */
    suspend fun applyGpuRenderingPriority(
        executor: ShellExecutor,
        packageName: String,
        enabled: Boolean,
    ): ShellResult {
        if (!PACKAGE_NAME.matches(packageName)) return ShellResult(success = false)
        val nice = if (enabled) -16 else -4
        return executor.runTweak(
            """
            pid="${'$'}(pidof $packageName 2>/dev/null | awk '{print ${'$'}1}')"
            [ -z "${'$'}pid" ] && nothing
            for t in /proc/${'$'}pid/task/*; do
              [ -n "${'$'}pid" ] || break
              case "${'$'}(cat "${'$'}t/comm" 2>/dev/null)" in
                RenderThread*|UnityGfxDevice*|UnityMain*|GLThread*|RHIThread*|GameThread*)
                  if renice -n $nice -p "${'$'}{t##*/}" >/dev/null 2>&1; then OK=${'$'}((OK+1)); else BAD=${'$'}((BAD+1)); fi ;;
              esac
            done
            """,
        )
    }

    suspend fun applyDozeDisable(executor: ShellExecutor, enabled: Boolean): ShellResult =
        executor.exec("dumpsys deviceidle ${if (enabled) "disable" else "enable"}")

    suspend fun applyIoSchedulerBoost(executor: ShellExecutor, enabled: Boolean): ShellResult =
        executor.runTweak(
            if (enabled) {
                """
                for q in $IO_SCHEDULERS; do
                  [ -e "${'$'}q" ] && pick "${'$'}q" "${'$'}(cat "${'$'}q" 2>/dev/null | tr -d '[]')" kyber ssg bfq mq-deadline deadline
                done
                """
            } else {
                "for q in $IO_SCHEDULERS; do back \"\$q\"; done"
            },
        )

    /** Berlaku untuk aplikasi yang dibuka setelah zygote membaca ulang properti (soft reboot). */
    suspend fun applyVmHeapBoost(executor: ShellExecutor, enabled: Boolean): ShellResult =
        executor.runTweak(
            if (enabled) {
                "pput dalvik.vm.heapgrowthlimit 512m\npput dalvik.vm.heapsize 1024m"
            } else {
                "pback dalvik.vm.heapgrowthlimit\npback dalvik.vm.heapsize"
            },
        )

    suspend fun applyAnimationSpeed(executor: ShellExecutor, speed: AnimationSpeed): ShellResult =
        executor.runTweak(
            ANIMATION_KEYS.joinToString("\n") { key ->
                if (speed.scale != null) "sput global $key ${speed.scale}" else settingBack("global", key)
            },
        )

    suspend fun applyExtra(executor: ShellExecutor, tweak: ExtraTweak, enabled: Boolean): ShellResult =
        executor.runTweak(if (enabled) extraOn(tweak) else extraOff(tweak))

    private fun extraOn(tweak: ExtraTweak): String = when (tweak) {
        ExtraTweak.APP_BOOST ->
            """
            n=/dev/cpuctl/top-app/cpu.uclamp.min; [ -e ${'$'}n ] && put ${'$'}n 20.00
            n=/dev/stune/top-app/schedtune.boost; [ -e ${'$'}n ] && put ${'$'}n 10
            """
        // Kelompok core pertama adalah core hemat daya. Kalau hanya ada satu kelompok, tidak ada yang bisa dipisah.
        ExtraTweak.BACKGROUND_CORES ->
            """
            set -- /sys/devices/system/cpu/cpufreq/policy*
            little="${'$'}(cat /sys/devices/system/cpu/cpufreq/policy0/related_cpus 2>/dev/null)"
            first="${'$'}{little%% *}"; last="${'$'}{little##* }"
            if [ ${'$'}# -ge 2 ] && [ -n "${'$'}first" ] && [ "${'$'}first" != "${'$'}last" ]; then
              for n in $BACKGROUND_CPUS; do [ -e "${'$'}n" ] && put "${'$'}n" "${'$'}first-${'$'}last"; done
            fi
            """
        ExtraTweak.NETWORK ->
            """
            n=/proc/sys/net/ipv4/tcp_slow_start_after_idle; [ -e ${'$'}n ] && put ${'$'}n 0
            n=/proc/sys/net/ipv4/tcp_fastopen; [ -e ${'$'}n ] && put ${'$'}n 3
            n=/proc/sys/net/ipv4/tcp_mtu_probing; [ -e ${'$'}n ] && put ${'$'}n 1
            """
        ExtraTweak.LIGHT_STORAGE ->
            """
            for q in $BLOCK_QUEUES; do
              [ -e "${'$'}q/iostats" ] && put "${'$'}q/iostats" 0
              [ -e "${'$'}q/add_random" ] && put "${'$'}q/add_random" 0
            done
            """
        ExtraTweak.WIFI_SCAN -> "sput global wifi_scan_always_enabled 0\nsput global ble_scan_always_enabled 0"
        ExtraTweak.PHANTOM_PROCESS ->
            """
            sput global settings_enable_monitor_phantom_procs false
            device_config put activity_manager max_phantom_processes 2147483647 >/dev/null 2>&1
            if [ "${'$'}(device_config get activity_manager max_phantom_processes 2>/dev/null)" = 2147483647 ]; then good; else bad; fi
            """
        // Hanya dinaikkan; perangkat yang sudah memakai nilai lebih besar dibiarkan.
        ExtraTweak.READ_AHEAD ->
            """
            for q in $BLOCK_QUEUES; do
              n="${'$'}q/read_ahead_kb"; [ -e "${'$'}n" ] || continue
              if [ "${'$'}(rd "${'$'}n")" -lt 512 ] 2>/dev/null; then put "${'$'}n" 512; else good; fi
            done
            """
        // Setelan ini tidak berarti di Android yang lebih lama, jadi jangan dilaporkan berhasil di sana.
        ExtraTweak.APP_FREEZER -> sinceSdk(30, "sput global cached_apps_freezer enabled")
        ExtraTweak.NO_BLUR -> sinceSdk(31, "sput global disable_window_blurs 1")
        ExtraTweak.TCP_BBR ->
            "pick $TCP_CONTROL \"\$(cat /proc/sys/net/ipv4/tcp_available_congestion_control 2>/dev/null)\" bbr"
        ExtraTweak.MOBILE_DATA_IDLE -> "sput global mobile_data_always_on 0"
    }

    private fun extraOff(tweak: ExtraTweak): String = when (tweak) {
        ExtraTweak.APP_BOOST -> "back /dev/cpuctl/top-app/cpu.uclamp.min\nback /dev/stune/top-app/schedtune.boost"
        ExtraTweak.BACKGROUND_CORES -> "for n in $BACKGROUND_CPUS; do back \"\$n\"; done"
        ExtraTweak.NETWORK ->
            "for n in tcp_slow_start_after_idle tcp_fastopen tcp_mtu_probing; do back /proc/sys/net/ipv4/\$n; done"
        ExtraTweak.LIGHT_STORAGE ->
            "for q in $BLOCK_QUEUES; do back \"\$q/iostats\"; back \"\$q/add_random\"; done"
        ExtraTweak.WIFI_SCAN ->
            settingBack("global", "wifi_scan_always_enabled") + "\n" + settingBack("global", "ble_scan_always_enabled")
        // Batas proses hanya dihapus kalau nilainya memang dari sini.
        ExtraTweak.PHANTOM_PROCESS ->
            settingBack("global", "settings_enable_monitor_phantom_procs") + """

            if [ "${'$'}(device_config get activity_manager max_phantom_processes 2>/dev/null)" = 2147483647 ]; then
              device_config delete activity_manager max_phantom_processes >/dev/null 2>&1
            fi
            """
        ExtraTweak.READ_AHEAD -> "for q in $BLOCK_QUEUES; do back \"\$q/read_ahead_kb\"; done"
        ExtraTweak.APP_FREEZER -> settingBack("global", "cached_apps_freezer")
        ExtraTweak.NO_BLUR -> settingBack("global", "disable_window_blurs")
        ExtraTweak.TCP_BBR -> "back $TCP_CONTROL"
        ExtraTweak.MOBILE_DATA_IDLE -> settingBack("global", "mobile_data_always_on")
    }

    private fun sinceSdk(sdk: Int, command: String) =
        "if [ \"\$(getprop ro.build.version.sdk)\" -ge $sdk ]; then $command; else bad; fi"

    /** Pulihkan setelan hanya kalau pernah diubah dari sini; setelan milik pengguna tidak disentuh. */
    private fun settingBack(namespace: String, key: String) =
        "if sknown $namespace $key; then sback $namespace $key null; else nothing; fi"

    suspend fun resetExtras(executor: ShellExecutor): List<ShellResult> =
        ExtraTweak.entries.map { applyExtra(executor, it, enabled = false) } +
            applyAnimationSpeed(executor, AnimationSpeed.DEFAULT)

    /** Hanya tweak yang aktif di profil yang diterapkan; sisanya tetap mengikuti tweak global. */
    suspend fun applyGameProfile(executor: ShellExecutor, profile: GameProfile): List<ShellResult> = buildList {
        if (profile.cpuPerformanceMode) add(applyCpuGovernor(executor, CpuGovernor.PERFORMANCE))
        if (profile.ramPriorityMode) add(applyRamPriority(executor, true))
        if (profile.thermalThrottleOverride) add(applyThermalThrottleOverride(executor, true))
        if (profile.gpuPerformanceMode) add(applyGpuPerformanceMode(executor, true))
        if (profile.ioSchedulerBoost) add(applyIoSchedulerBoost(executor, true))
        if (profile.vmHeapBoost) add(applyVmHeapBoost(executor, true))
        if (profile.gpuRenderingPriority) add(applyGpuRenderingPriority(executor, profile.packageName, true))
    }

    /** Pulihkan semua tweak root ke nilai asli. */
    suspend fun resetRootTweaksOnly(executor: ShellExecutor, packageName: String? = null): List<ShellResult> = buildList {
        add(applyCpuGovernor(executor, CpuGovernor.UNIVERSAL))
        add(applyRamPriority(executor, enabled = false))
        add(applyThermalThrottleOverride(executor, enabled = false))
        add(applyGpuPerformanceMode(executor, enabled = false))
        add(applyIoSchedulerBoost(executor, enabled = false))
        add(applyVmHeapBoost(executor, enabled = false))
        if (packageName != null) add(applyGpuRenderingPriority(executor, packageName, enabled = false))
    }

    /** Terapkan lagi tweak root global yang tersimpan (setelah reboot atau setelah profil game selesai). */
    suspend fun applySavedRootTweaks(executor: ShellExecutor, saved: AppPreferences): List<ShellResult> = buildList {
        if (saved.cpuGovernor != CpuGovernor.UNIVERSAL) add(applyCpuGovernor(executor, saved.cpuGovernor))
        if (saved.ramPriorityMode) add(applyRamPriority(executor, true))
        if (saved.thermalThrottleOverride) add(applyThermalThrottleOverride(executor, true))
        if (saved.gpuPerformanceMode) add(applyGpuPerformanceMode(executor, true))
        if (saved.ioSchedulerBoost) add(applyIoSchedulerBoost(executor, true))
        if (saved.vmHeapBoost) add(applyVmHeapBoost(executor, true))
    }

    /** Tweak lain yang hilang saat reboot. Nilai Settings Android bertahan sendiri. */
    suspend fun applySavedAfterBoot(executor: ShellExecutor, saved: AppPreferences): List<ShellResult> = buildList {
        addAll(applySavedRootTweaks(executor, saved))
        if (saved.touchBoostEnabled) add(applyTouchBoost(executor, true))
        if (saved.dozeDisabled) add(applyDozeDisable(executor, true))
        saved.extraTweaks.filter { it.volatile }.forEach { add(applyExtra(executor, it, true)) }
    }

    suspend fun readBootId(executor: ShellExecutor): String? =
        executor.exec("cat /proc/sys/kernel/random/boot_id").output.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private companion object {
        val PACKAGE_NAME = Regex("[A-Za-z0-9_.]+")

        val ANIMATION_KEYS = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
        const val BACKGROUND_CPUS = "/dev/cpuset/background/cpus /dev/cpuset/system-background/cpus"
        const val BLOCK_QUEUES = "/sys/block/sd*/queue /sys/block/mmcblk*/queue /sys/block/nvme*/queue"
        const val TCP_CONTROL = "/proc/sys/net/ipv4/tcp_congestion_control"
        const val CPU_GOVERNORS = "/sys/devices/system/cpu/cpufreq/policy*/scaling_governor"
        const val GPU_GOVERNORS =
            "/sys/class/kgsl/kgsl-3d0/devfreq/governor /sys/class/devfreq/*mali*/governor /sys/class/devfreq/*.gpu/governor"
        const val GED_BOUND = "/sys/module/ged/parameters/gpu_freq_bound"
        const val IO_SCHEDULERS =
            "/sys/block/sd*/queue/scheduler /sys/block/mmcblk*/queue/scheduler /sys/block/nvme*/queue/scheduler"
        const val TOUCH_NODES =
            "/proc/touchpanel/game_switch_enable /sys/module/msm_performance/parameters/touchboost /sys/power/pnpmgr/touch_boost"

        /**
         * Fungsi shell bersama:
         *  put/back   : node sysfs/procfs  (tulis + verifikasi / pulihkan)
         *  sput/sback : Android Settings   (tulis + verifikasi / pulihkan)
         *  pput/pback : system property    (tulis + verifikasi / pulihkan)
         *  pick       : pilih kandidat pertama yang didukung, lalu put
         */
        val PRELUDE = """
            OK=0; BAD=0
            AXB=/data/local/tmp/.aetherx/boot; AXS=/data/local/tmp/.aetherx/settings
            BID="${'$'}(cat /proc/sys/kernel/random/boot_id 2>/dev/null)"
            if [ "${'$'}(cat ${'$'}AXB/id 2>/dev/null)" != "${'$'}BID" ]; then rm -rf /data/local/tmp/.aetherx/boot; fi
            mkdir -p ${'$'}AXB ${'$'}AXS; chmod 700 /data/local/tmp/.aetherx; echo "${'$'}BID" > ${'$'}AXB/id
            good() { OK=${'$'}((OK+1)); }
            bad() { BAD=${'$'}((BAD+1)); }
            nothing() { echo AETHERX_NOTHING; }
            slot() { echo "${'$'}AXB/f${'$'}(readlink -f "${'$'}1" 2>/dev/null | tr '/' '_')"; }
            known() { [ -f "${'$'}(slot "${'$'}1")" ]; }
            rd() {
              v="${'$'}(cat "${'$'}1" 2>/dev/null)"
              case "${'$'}v" in *\[*\]*) v="${'$'}{v#*\[}"; v="${'$'}{v%%\]*}" ;; esac
              echo "${'$'}v"
            }
            wr() {
              if ! echo "${'$'}2" 2>/dev/null > "${'$'}1"; then
                chmod u+w "${'$'}1" 2>/dev/null; echo "${'$'}2" 2>/dev/null > "${'$'}1"
              fi 2>/dev/null
              [ "${'$'}(rd "${'$'}1")" = "${'$'}2" ]
            }
            put() {
              s="${'$'}(slot "${'$'}1")"
              [ -f "${'$'}s" ] || rd "${'$'}1" > "${'$'}s"
              if wr "${'$'}1" "${'$'}2"; then good; else bad; fi
            }
            back() {
              [ -e "${'$'}1" ] || { nothing; return; }
              s="${'$'}(slot "${'$'}1")"
              [ -f "${'$'}s" ] || { nothing; return; }
              if wr "${'$'}1" "${'$'}(cat "${'$'}s")"; then rm -f "${'$'}s"; good; else bad; fi
            }
            pick() {
              node="${'$'}1"; avail="${'$'}2"; shift 2
              for c in "${'$'}@"; do
                case " ${'$'}avail " in *" ${'$'}c "*) put "${'$'}node" "${'$'}c"; return ;; esac
              done
              bad
            }
            same() { [ "${'$'}1" = "${'$'}2" ] || [ "${'$'}{1%.0}" = "${'$'}{2%.0}" ]; }
            sknown() { [ -f "${'$'}AXS/${'$'}1.${'$'}2" ]; }
            sput() {
              s="${'$'}AXS/${'$'}1.${'$'}2"
              [ -f "${'$'}s" ] || settings get "${'$'}1" "${'$'}2" > "${'$'}s" 2>/dev/null
              settings put "${'$'}1" "${'$'}2" "${'$'}3" 2>/dev/null
              if same "${'$'}(settings get "${'$'}1" "${'$'}2" 2>/dev/null)" "${'$'}3"; then good; else bad; fi
            }
            sback() {
              s="${'$'}AXS/${'$'}1.${'$'}2"; o="${'$'}3"
              [ -f "${'$'}s" ] && o="${'$'}(cat "${'$'}s")"
              if [ -z "${'$'}o" ] || [ "${'$'}o" = "null" ]; then
                settings delete "${'$'}1" "${'$'}2" >/dev/null 2>&1; o=null
              else
                settings put "${'$'}1" "${'$'}2" "${'$'}o" 2>/dev/null
              fi
              if same "${'$'}(settings get "${'$'}1" "${'$'}2" 2>/dev/null)" "${'$'}o"; then rm -f "${'$'}s"; good; else bad; fi
            }
            pput() {
              s="${'$'}AXB/p${'$'}1"
              [ -f "${'$'}s" ] || getprop "${'$'}1" > "${'$'}s"
              setprop "${'$'}1" "${'$'}2" 2>/dev/null
              if [ "${'$'}(getprop "${'$'}1")" = "${'$'}2" ]; then good; else bad; fi
            }
            pback() {
              s="${'$'}AXB/p${'$'}1"
              [ -f "${'$'}s" ] || { nothing; return; }
              setprop "${'$'}1" "${'$'}(cat "${'$'}s")" 2>/dev/null
              if [ "${'$'}(getprop "${'$'}1")" = "${'$'}(cat "${'$'}s")" ]; then rm -f "${'$'}s"; good; else bad; fi
            }
        """.trimIndent()
    }
}
