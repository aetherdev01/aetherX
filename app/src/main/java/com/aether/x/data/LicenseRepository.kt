package com.aether.x.data

import android.content.Context
import android.util.Log
import com.aether.x.core.security.LicenseVault
import com.aether.x.core.security.TrustedClock
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await

sealed interface LicenseResult {

    data class Valid(val expiresAtMillis: Long) : LicenseResult

    data object NotFound : LicenseResult

    data object Revoked : LicenseResult

    data object BoundToOtherDevice : LicenseResult

    data class Expired(val expiredAtMillis: Long) : LicenseResult

    data object NetworkError : LicenseResult

    /** APK ditandatangani ulang oleh pihak lain; lisensi tidak diproses. */
    data object Unofficial : LicenseResult

    /** Terlalu banyak percobaan gagal — rate limit CLIENT-SIDE (lihat LicenseAttemptGuard). */
    data class RateLimited(val remainingSeconds: Int) : LicenseResult
}

/**
 * Lisensi dibaca dan diklaim langsung ke Firestore: APK dibagikan lewat Telegram, sehingga App Check
 * dengan Play Integrity tidak bisa dipakai. Penjaga utamanya `firestore.rules` di server, yang hanya
 * mengizinkan klaim kode yang belum dipakai. Pemeriksaan di aplikasi hanya lapisan tambahan.
 */
class LicenseRepository(context: Context) {

    private val appContext = context.applicationContext

    private val firestore by lazy { FirebaseFirestore.getInstance() }

    private companion object {
        const val TAG = "LicenseRepository"
        const val POLL_INTERVAL_MILLIS = 60_000L
        const val COLLECTION = "licenses"

        const val FIELD_DEVICE_ID = "deviceId"
        const val FIELD_STATUS = "status"
        const val FIELD_ACTIVATED_AT = "activatedAt"
        const val FIELD_EXPIRES_AT = "expiresAt"

        const val STATUS_UNUSED = "unused"
        const val STATUS_ACTIVE = "active"
    }

    private val deviceId: String by lazy { DeviceId.read(appContext) }

    suspend fun activate(key: String): LicenseResult {
        val trimmedKey = key.trim()
        if (trimmedKey.isEmpty()) return LicenseResult.NotFound
        // Diperiksa sebelum klaim supaya kode pengguna tidak hangus di APK modifikasi.
        if (LicenseVault.isModified(appContext)) return LicenseResult.Unofficial
        TrustedClock.sync()

        val docRef = firestore.collection(COLLECTION).document(trimmedKey)

        return runCatching {
            firestore.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (!snapshot.exists()) {
                    return@runTransaction LicenseResult.NotFound
                }

                val status = snapshot.getString(FIELD_STATUS)
                val boundDeviceId = snapshot.getString(FIELD_DEVICE_ID)
                val expiresAt = snapshot.getTimestamp(FIELD_EXPIRES_AT)

                when {
                    // Sudah terikat ke device INI sebelumnya — anggap sukses
                    // lagi (mis. pengguna re-input key yang sama setelah
                    // clear app data), tidak perlu tulis ulang dokumen.
                    boundDeviceId == deviceId && status == STATUS_ACTIVE -> {
                        val millis = expiresAt?.toDate()?.time
                        if (millis != null && millis > TrustedClock.now()) {
                            LicenseResult.Valid(millis)
                        } else if (millis != null) {
                            LicenseResult.Expired(millis)
                        } else {
                            LicenseResult.NetworkError
                        }
                    }

                    boundDeviceId != null && boundDeviceId != deviceId -> {
                        LicenseResult.BoundToOtherDevice
                    }

                    status != STATUS_UNUSED -> {
                        LicenseResult.Revoked
                    }

                    expiresAt != null && expiresAt.toDate().time <= TrustedClock.now() -> {
                        LicenseResult.Expired(expiresAt.toDate().time)
                    }

                    else -> {
                        // Klaim key ini untuk device sekarang — field yang
                        // ditulis di sini WAJIB persis cocok dengan yang
                        // diwajibkan firestore.rules (match /licenses/{key}
                        // allow update), kalau tidak
                        // transaksi akan ditolak PERMISSION_DENIED oleh
                        // server walau logic di atas sudah lolos di client.
                        val updates = mapOf(
                            FIELD_DEVICE_ID to deviceId,
                            FIELD_STATUS to STATUS_ACTIVE,
                            FIELD_ACTIVATED_AT to FieldValue.serverTimestamp(),
                        )
                        val millis = expiresAt?.toDate()?.time ?: return@runTransaction LicenseResult.NetworkError
                        tx.update(docRef, updates)
                        LicenseResult.Valid(millis)
                    }
                }
            }.await()
        }.getOrElse { e -> mapFirestoreException(e) }
    }

    /**
     * Cek ulang status lisensi yang sudah pernah diaktivasi, dipanggil
     * berkala oleh [MembershipViewModel]. Baca dokumen langsung (bukan
     * snapshot listener realtime) supaya konsisten dengan pola polling
     * yang sudah ada — bisa diganti addSnapshotListener nanti kalau mau
     * update instan tanpa nunggu interval.
     */
    fun observe(key: String): Flow<LicenseResult> = flow {
        while (true) {
            emit(revalidateOnce(key))
            delay(POLL_INTERVAL_MILLIS)
        }
    }

    /**
     * Cek ulang lisensi tersimpan ke server tanpa membuka halaman Membership, supaya lisensi yang dicabut
     * atau habis langsung berhenti. Mengembalikan false bila server tidak terjangkau.
     */
    suspend fun refreshCache(preferences: AetherXPreferences): Boolean {
        val key = preferences.preferences.first().licenseKey ?: return true
        when (val result = revalidateOnce(key)) {
            is LicenseResult.Valid ->
                if (preferences.preferences.first().licenseKey == key) preferences.setLicenseCache(key, result.expiresAtMillis)
            is LicenseResult.Expired, LicenseResult.Revoked, LicenseResult.BoundToOtherDevice, LicenseResult.NotFound ->
                preferences.clearLicenseCache(onlyKey = key)
            LicenseResult.NetworkError, is LicenseResult.RateLimited -> return false
            LicenseResult.Unofficial -> Unit
        }
        return true
    }

    private suspend fun revalidateOnce(key: String): LicenseResult {
        val trimmedKey = key.trim()
        if (trimmedKey.isEmpty()) return LicenseResult.NotFound
        if (LicenseVault.isModified(appContext)) return LicenseResult.Unofficial
        TrustedClock.sync()

        return runCatching {
            val snapshot = firestore.collection(COLLECTION).document(trimmedKey).get(Source.SERVER).await()
            if (!snapshot.exists()) return@runCatching LicenseResult.NotFound

            val status = snapshot.getString(FIELD_STATUS)
            val boundDeviceId = snapshot.getString(FIELD_DEVICE_ID)
            val expiresAt = snapshot.getTimestamp(FIELD_EXPIRES_AT)?.toDate()?.time

            when {
                boundDeviceId != deviceId -> LicenseResult.BoundToOtherDevice
                status != STATUS_ACTIVE -> LicenseResult.NotFound
                expiresAt == null -> LicenseResult.NetworkError
                expiresAt <= TrustedClock.now() -> LicenseResult.Expired(expiresAt)
                else -> LicenseResult.Valid(expiresAt)
            }
        }.getOrElse { e -> mapFirestoreException(e) }
    }

    private fun mapFirestoreException(e: Throwable): LicenseResult {
        val firestoreException = e as? FirebaseFirestoreException
            ?: return LicenseResult.NetworkError.also {
                Log.w(TAG, "Gagal mengakses Firestore lisensi", e)
            }

        return when (firestoreException.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> LicenseResult.Revoked
            FirebaseFirestoreException.Code.NOT_FOUND -> LicenseResult.NotFound
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> LicenseResult.NetworkError
            else -> {
                Log.w(TAG, "Firestore lisensi mengembalikan error tak terduga: ${firestoreException.code}", e)
                LicenseResult.NetworkError
            }
        }
    }
}
