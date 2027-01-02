package com.aether.x.core.device

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlin.math.abs

data class SpaceStat(val freeBytes: Long, val totalBytes: Long) {
    val usedFraction: Float get() = if (totalBytes > 0) 1f - freeBytes.toFloat() / totalBytes else 0f
}

data class NetworkStat(val downPerSecond: Long, val upPerSecond: Long)

data class PowerStat(
    val percent: Int?,
    val charging: Boolean,
    val full: Boolean,
    val watt: Float?,
    val ampere: Float?,
    val volt: Float?,
    /** Saat mengisi: sampai penuh. Saat dipakai: perkiraan sampai habis. */
    val remainingMinutes: Int?,
)

data class LiveSample(
    val ram: SpaceStat?,
    val storage: SpaceStat?,
    /** null = belum ada dua pembacaan, atau HP tidak menyediakan hitungan data. */
    val network: NetworkStat?,
    val power: PowerStat?,
)

/** Pembacaan ringan tanpa root untuk kartu monitor Dasbor. Berhenti saat tidak ada yang mengumpulkan. */
object LiveStats {
    private const val INTERVAL_MS = 2_000L

    fun samples(context: Context): Flow<LiveSample> = flow {
        val app = context.applicationContext
        var traffic: LongArray? = null
        var smoothCurrent = 0f
        while (true) {
            val now = readTraffic()
            val network = traffic?.let { before -> now?.let { speed(before, it) } }
            val first = traffic == null
            traffic = now
            val power = runCatching {
                readPower(app) { current ->
                    smoothCurrent = if (smoothCurrent == 0f) current else smoothCurrent * 0.8f + current * 0.2f
                    smoothCurrent
                }
            }.getOrNull()
            emit(LiveSample(runCatching { readRam(app) }.getOrNull(), runCatching { readStorage() }.getOrNull(), network, power))
            delay(if (first) 800L else INTERVAL_MS)
        }
    }.flowOn(Dispatchers.IO)

    private fun readRam(context: Context): SpaceStat {
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return SpaceStat(info.availMem, info.totalMem)
    }

    private fun readStorage(): SpaceStat =
        StatFs(Environment.getDataDirectory().path).let { SpaceStat(it.availableBytes, it.totalBytes) }

    private fun readTraffic(): LongArray? {
        val down = TrafficStats.getTotalRxBytes()
        val up = TrafficStats.getTotalTxBytes()
        val unsupported = TrafficStats.UNSUPPORTED.toLong()
        return if (down == unsupported || up == unsupported) null
        else longArrayOf(down, up, SystemClock.elapsedRealtime())
    }

    private fun speed(before: LongArray, now: LongArray): NetworkStat? {
        val elapsed = now[2] - before[2]
        if (elapsed <= 0) return null
        fun rate(index: Int) = ((now[index] - before[index]).coerceAtLeast(0) * 1000 / elapsed)
        return NetworkStat(rate(0), rate(1))
    }

    private fun readPower(context: Context, smooth: (Float) -> Float): PowerStat? {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = if (level >= 0) level * 100 / scale else null
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val full = status == BatteryManager.BATTERY_STATUS_FULL
        val charging = full || status == BatteryManager.BATTERY_STATUS_CHARGING
        val milliVolt = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0).takeIf { it > 100 }
        // Sebagian HP melaporkan mikroampere, sebagian miliampere; tandanya pun tidak seragam.
        val milliAmp = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            .takeIf { it != Int.MIN_VALUE && it != 0 }
            ?.let { abs(it.toLong()) }
            ?.let { if (it >= 20_000) it / 1000f else it.toFloat() }
        val minutes = when {
            full -> null
            charging -> manager.computeChargeTimeRemaining().takeIf { it > 0 }?.let { (it / 60_000).toInt() }
            else -> milliAmp?.let { minutesLeft(manager, percent, smooth(it)) }
        }
        return PowerStat(
            percent = percent,
            charging = charging,
            full = full,
            watt = if (milliAmp != null && milliVolt != null) milliAmp * milliVolt / 1_000_000f else null,
            ampere = milliAmp?.let { it / 1000f },
            volt = milliVolt?.let { it / 1000f },
            remainingMinutes = minutes,
        )
    }

    private fun minutesLeft(manager: BatteryManager, percent: Int?, currentMa: Float): Int? {
        if (percent == null || percent <= 0 || currentMa < 20f) return null
        val leftMah = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            .takeIf { it > 0 }?.let { it / 1000f } ?: return null
        // Penghitung yang satuannya salah menghasilkan kapasitas tidak masuk akal; jangan ditampilkan.
        if (leftMah * 100 / percent !in 500f..30_000f) return null
        return (leftMah / currentMa * 60).toInt().takeIf { it in 1..(72 * 60) }
    }
}
