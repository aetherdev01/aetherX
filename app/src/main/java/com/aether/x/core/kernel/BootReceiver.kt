package com.aether.x.core.kernel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aether.x.core.monitor.GameProfileMonitorService

/** Menyalakan layanan AetherX setelah boot, hanya jika ada fitur yang membutuhkannya. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!KernelConfigStore.get(context).config.value.needsServiceAtBoot) return
        runCatching { GameProfileMonitorService.start(context) }
    }
}
