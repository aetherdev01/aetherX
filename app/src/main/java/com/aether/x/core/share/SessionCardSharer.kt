package com.aether.x.core.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.aether.x.core.monitor.GameSession
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Subclass sendiri supaya tidak bentrok dengan FileProvider milik library lain di manifest. */
class ShareFileProvider : FileProvider()

/** Menyimpan kartu ke cache lalu menyiapkan intent berbagi. Tidak butuh izin penyimpanan. */
object SessionCardSharer {
    private const val MAX_AGE_MS = 24 * 60 * 60 * 1000L

    suspend fun createIntent(context: Context, session: GameSession, card: Bitmap, text: String): Intent =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "shared")
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Folder berbagi tidak bisa dibuat")
            // Kartu baru tidak dihapus: aplikasi penerima mungkin masih membacanya.
            val now = System.currentTimeMillis()
            dir.listFiles()?.forEach { if (now - it.lastModified() > MAX_AGE_MS) it.delete() }

            val file = File(dir, "aetherx_${session.startedAtMs}.png")
            file.outputStream().use { out ->
                if (!card.compress(Bitmap.CompressFormat.PNG, 100, out)) throw IOException("Gambar gagal disimpan")
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, text)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
}
