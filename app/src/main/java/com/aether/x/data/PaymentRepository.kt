package com.aether.x.data

import android.content.Context
import com.aether.x.R
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Tagihan dari server pembayaran. [key] hanya terisi setelah server memastikan uangnya masuk. */
data class PaymentOrder(
    val id: String,
    val status: Status,
    val link: String?,
    val key: String?,
) {
    enum class Status { PENDING, PAID, EXPIRED }
}

/** Ditolak server dengan alasan pasti; berbeda dari gangguan jaringan yang bisa dicoba lagi. */
class PaymentRejected(val code: String) : IOException(code)

/**
 * Aplikasi hanya meminta tagihan dan menanyakan statusnya. Harga, pengecekan pembayaran, dan pembuatan
 * kode lisensi seluruhnya di server, jadi tidak ada kunci pembayaran di dalam APK.
 */
class PaymentRepository(context: Context) {
    private val baseUrl = context.getString(R.string.membership_pay_server).trimEnd('/')
    private val deviceId by lazy { DeviceId.read(context.applicationContext) }
    private val store = context.applicationContext.getSharedPreferences("payment", Context.MODE_PRIVATE)

    /** False selama alamat server belum diisi; tombol Beli lalu memakai tautan lama. */
    val available: Boolean = baseUrl.startsWith("https://")

    /** Pesanan yang belum selesai, supaya pembayaran tetap diproses walau aplikasi sempat ditutup. */
    var pendingOrderId: String?
        get() = store.getString(KEY_PENDING, null)
        set(value) = store.edit().putString(KEY_PENDING, value).apply()

    suspend fun createOrder(): PaymentOrder =
        request("/orders", JSONObject().put("deviceId", deviceId)).also { pendingOrderId = it.id }

    suspend fun order(id: String): PaymentOrder = request("/orders/$id", null)

    private suspend fun request(path: String, body: JSONObject?): PaymentOrder = withContext(Dispatchers.IO) {
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.useCaches = false
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val reason = runCatching {
                    JSONObject(connection.errorStream.bufferedReader().use { it.readText() }).getString("error")
                }.getOrDefault("http_$code")
                if (code in 400..499 && code != 429) throw PaymentRejected(reason)
                throw IOException(reason)
            }
            parse(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(text: String): PaymentOrder = try {
        val json = JSONObject(text)
        PaymentOrder(
            id = json.getString("orderId"),
            status = when (json.getString("status")) {
                "paid" -> PaymentOrder.Status.PAID
                "expired" -> PaymentOrder.Status.EXPIRED
                else -> PaymentOrder.Status.PENDING
            },
            link = json.optString("link").takeIf { it.startsWith("https://") },
            key = json.optString("key").takeIf { it.isNotBlank() },
        )
    } catch (e: org.json.JSONException) {
        throw IOException(e)
    }

    private companion object {
        const val KEY_PENDING = "pending_order"
        const val TIMEOUT_MS = 20_000
    }
}
