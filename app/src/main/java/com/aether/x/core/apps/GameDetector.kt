package com.aether.x.core.apps

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Menentukan apakah sebuah aplikasi adalah game, tanpa daftar package:
 * 1. kategori resmi dari developer atau toko aplikasi;
 * 2. bila kategori kosong (umumnya APK sideload): metadata game, activity engine,
 *    isi APK, lalu kata khas game di nama aplikasi atau package.
 */
object GameDetector {

    private class Verdict(val lastUpdateTime: Long, val isGame: Boolean)

    private val verdicts = ConcurrentHashMap<String, Verdict>()

    // Diberi kategori game oleh pembuatnya, tetapi bukan game.
    private val notGames = setOf("com.google.android.play.games")

    /** Panggil di luar main thread: APK tanpa kategori diperiksa isinya sekali per versi. */
    fun isGame(context: Context, packageName: String): Boolean {
        val info = try {
            context.packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
        } catch (e: PackageManager.NameNotFoundException) {
            return false
        }
        return isGame(context, info)
    }

    fun isGame(context: Context, info: ApplicationInfo): Boolean {
        if (info.packageName == context.packageName || info.packageName in notGames) return false
        val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
        @Suppress("DEPRECATION")
        val declared = info.category == ApplicationInfo.CATEGORY_GAME || info.flags and ApplicationInfo.FLAG_IS_GAME != 0
        // Game Space, Game Turbo, dan sejenisnya bawaan vendor sering memakai kategori game.
        if (declared) return !(system && GameSignals.isGameTool(info.packageName, ""))
        if (system || info.category != ApplicationInfo.CATEGORY_UNDEFINED) return false
        return inspect(context.packageManager, info)
    }

    private fun inspect(pm: PackageManager, info: ApplicationInfo): Boolean {
        val updated = runCatching { pm.getPackageInfo(info.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        verdicts[info.packageName]?.let { if (it.lastUpdateTime == updated) return it.isGame }
        val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault("")
        val result = info.metaData?.keySet().orEmpty().any(GameSignals::isGameMetaData) ||
            GameSignals.nameLooksLikeGame(info.packageName, label) ||
            hasEngineActivity(pm, info.packageName) ||
            hasEngineFiles(info)
        verdicts[info.packageName] = Verdict(updated, result)
        return result
    }

    private fun hasEngineActivity(pm: PackageManager, packageName: String): Boolean = runCatching {
        pm.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES).activities.orEmpty()
            .any { GameSignals.isGameActivity(it.name) }
    }.getOrDefault(false)

    private fun hasEngineFiles(info: ApplicationInfo): Boolean =
        (listOfNotNull(info.sourceDir) + info.splitSourceDirs.orEmpty()).any { GameSignals.apkLooksLikeGame(File(it)) }
}
