package com.aether.x.core.kernel

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class ModuleUpdate(val version: String, val versionCode: Long, val zipUrl: String, val changelogUrl: String?)

/** [failed] = jumlah modul yang info versinya tidak bisa diambil. */
data class ModuleUpdateCheck(val updates: Map<String, ModuleUpdate>, val failed: Int)

/**
 * Pembaruan modul lewat `updateJson` di module.prop, format yang sama dengan Magisk, KernelSU,
 * dan APatch. Hanya HTTPS, dan hanya alamat yang ditulis pembuat modul yang dihubungi.
 */
object ModuleUpdates {
    private const val MAX_TEXT_BYTES = 64 * 1024
    private const val MAX_CHANGELOG_CHARS = 6_000
    private const val MAX_PARALLEL = 4

    suspend fun check(modules: List<RootModule>): ModuleUpdateCheck = coroutineScope {
        val gate = Semaphore(MAX_PARALLEL)
        val results = modules.filter { it.updateJson != null && !it.pendingRemoval }.map { module ->
            async(Dispatchers.IO) {
                gate.withPermit { module to runCatching { parse(readText(module.updateJson!!)) }.getOrNull() }
            }
        }.awaitAll()
        ModuleUpdateCheck(
            updates = results.mapNotNull { (module, latest) ->
                latest?.takeIf { it.versionCode > module.versionCode }?.let { module.id to it }
            }.toMap(),
            failed = results.count { it.second == null },
        )
    }

    suspend fun changelog(update: ModuleUpdate): String? = withContext(Dispatchers.IO) {
        update.changelogUrl?.let { url ->
            runCatching { readText(url) }.getOrNull()?.trim()
                // Sebagian modul memberi halaman web, bukan teks.
                ?.takeIf { it.isNotEmpty() && !it.startsWith("<") }
                ?.take(MAX_CHANGELOG_CHARS)
        }
    }

    /** @return true bila seluruh berkas terunduh; false bila gagal atau [active] menjadi false. */
    suspend fun download(url: String, target: File, active: () -> Boolean, onProgress: (Float) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                open(url) { connection ->
                    val total = connection.contentLengthLong
                    var done = 0L
                    var shown = -1
                    connection.inputStream.use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (!active()) throw IOException("cancelled")
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                done += read
                                val percent = if (total > 0) (done * 100 / total).toInt() else -1
                                if (percent != shown) {
                                    shown = percent
                                    onProgress(percent / 100f)
                                }
                            }
                        }
                    }
                    done > 0 && (total <= 0 || done == total)
                }
            }.getOrDefault(false)
        }

    private fun parse(text: String): ModuleUpdate {
        val json = JSONObject(text)
        val zip = json.getString("zipUrl")
        require(zip.startsWith("https://"))
        return ModuleUpdate(
            version = json.optString("version"),
            versionCode = json.getLong("versionCode"),
            zipUrl = zip,
            changelogUrl = json.optString("changelog").takeIf { it.startsWith("https://") },
        )
    }

    private fun readText(url: String): String = open(url) { connection ->
        connection.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (output.size() < MAX_TEXT_BYTES) {
                val read = input.read(buffer, 0, minOf(buffer.size, MAX_TEXT_BYTES - output.size()))
                if (read < 0) break
                output.write(buffer, 0, read)
            }
            output.toString("UTF-8").removePrefix("\uFEFF")
        }
    }

    private fun <T> open(url: String, block: (HttpURLConnection) -> T): T {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            // Bawaan Android menyertakan tipe HP; pembuat modul tidak perlu tahu.
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            return block(connection)
        } finally {
            connection.disconnect()
        }
    }
}
