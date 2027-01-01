package com.aether.x.core.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class InstalledGameEntry(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap,
)

object GameProfileCatalog {

    /** Ikon tampil paling besar sekitar 76dp; bitmap lebih besar hanya memberatkan scroll. */
    private const val MAX_ICON_PX = 256

    suspend fun loadInstalledGames(context: Context): List<InstalledGameEntry> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { GameDetector.isGame(context, it) && pm.getLaunchIntentForPackage(it.packageName) != null }
                .mapNotNull { loadEntry(pm, it) }
                .sortedBy { it.label.lowercase() }
        }

    /** Daftar game terpasang, dimuat ulang setiap kali ada aplikasi dipasang, diperbarui, atau dihapus. */
    fun installedGames(context: Context): Flow<List<InstalledGameEntry>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(Unit)
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate().map { loadInstalledGames(context) }

    suspend fun isGamePackage(context: Context, packageName: String): Boolean =
        withContext(Dispatchers.IO) { GameDetector.isGame(context, packageName) }

    suspend fun loadIconForPackage(context: Context, packageName: String): ImageBitmap? =
        withContext(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val appInfo = pm.getApplicationInfo(packageName, 0)
                drawableToImageBitmap(pm.getApplicationIcon(appInfo))
            } catch (t: Throwable) {
                null
            }
        }

    private fun loadEntry(pm: PackageManager, appInfo: ApplicationInfo): InstalledGameEntry? {
        val label = try {
            pm.getApplicationLabel(appInfo).toString()
        } catch (t: Throwable) {
            appInfo.packageName
        }
        val icon = try {
            drawableToImageBitmap(pm.getApplicationIcon(appInfo))
        } catch (t: Throwable) {
            return null
        }
        return InstalledGameEntry(packageName = appInfo.packageName, label = label, icon = icon)
    }

    internal fun drawableToImageBitmap(drawable: Drawable): ImageBitmap {
        val width = (drawable.intrinsicWidth.takeIf { it > 0 } ?: 108).coerceAtMost(MAX_ICON_PX)
        val height = (drawable.intrinsicHeight.takeIf { it > 0 } ?: 108).coerceAtMost(MAX_ICON_PX)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }
}
