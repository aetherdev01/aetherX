package com.aether.x.core.security

import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Jam untuk memeriksa masa berlaku. Setelah [sync], waktu dihitung dari jam server dan lama HP menyala,
 * jadi mengubah tanggal HP tidak memperpanjang lisensi. Sebelum itu jam HP yang dipakai.
 */
object TrustedClock {

    private const val TIME_URL = "https://firestore.googleapis.com/"
    private const val TIMEOUT_MS = 5_000

    @Volatile
    private var offset: Long? = null

    fun now(): Long = offset?.let { SystemClock.elapsedRealtime() + it } ?: System.currentTimeMillis()

    suspend fun sync() {
        if (offset != null) return
        val serverTime = withContext(Dispatchers.IO) { runCatching { fetch() }.getOrDefault(0L) }
        if (serverTime > 0L) offset = serverTime - SystemClock.elapsedRealtime()
    }

    private fun fetch(): Long {
        val connection = URL(TIME_URL).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "HEAD"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.useCaches = false
            connection.responseCode
            connection.date
        } finally {
            connection.disconnect()
        }
    }
}
