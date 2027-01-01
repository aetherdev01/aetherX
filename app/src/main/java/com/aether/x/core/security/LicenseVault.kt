package com.aether.x.core.security

import android.content.Context
import android.util.Base64
import java.security.MessageDigest

/**
 * Menyegel status lisensi yang disimpan di perangkat. Segelnya HMAC dari kode native yang terikat ke
 * kunci, masa berlaku, waktu verifikasi, dan perangkat, jadi mengedit berkas preferensi dengan root
 * atau menyalinnya ke HP lain tidak menghasilkan status member.
 */
object LicenseVault {

    private const val MODIFIED = -1

    @Volatile
    private var inspection: Int? = null

    private external fun nativeInspect(apkPath: String): Int

    private external fun nativeSeal(message: ByteArray): ByteArray?

    /** true bila APK ini ditandatangani dengan sertifikat selain milik rilis resmi. */
    fun isModified(context: Context): Boolean = inspect(context) == MODIFIED

    fun seal(context: Context, deviceId: String, key: String, expiresAtMillis: Long, verifiedAtMillis: Long): String? =
        digest(context, deviceId, key, expiresAtMillis, verifiedAtMillis)?.let { Base64.encodeToString(it, Base64.NO_WRAP) }

    fun matches(
        context: Context, seal: String, deviceId: String, key: String, expiresAtMillis: Long, verifiedAtMillis: Long,
    ): Boolean {
        val stored = runCatching { Base64.decode(seal, Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = digest(context, deviceId, key, expiresAtMillis, verifiedAtMillis) ?: return false
        return MessageDigest.isEqual(stored, expected)
    }

    private fun digest(context: Context, deviceId: String, key: String, expiresAt: Long, verifiedAt: Long): ByteArray? {
        inspect(context) ?: return null
        val message = listOf("v1", deviceId, key, expiresAt, verifiedAt).joinToString("\u0001")
        return runCatching { nativeSeal(message.toByteArray()) }.getOrNull()
    }

    /** null bila library native tidak bisa dimuat. */
    private fun inspect(context: Context): Int? = inspection ?: synchronized(this) {
        inspection ?: runCatching {
            System.loadLibrary("aetherX")
            nativeInspect(context.applicationInfo.sourceDir)
        }.getOrNull()?.also { inspection = it }
    }
}
