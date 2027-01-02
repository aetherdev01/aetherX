package com.aether.x.ui.membership

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.x.R
import com.aether.x.core.notification.AetherXNotifier
import com.aether.x.core.security.AttemptGuardResult
import com.aether.x.core.security.LicenseAttemptGuard
import com.aether.x.core.security.LicenseVault
import com.aether.x.data.AetherXPreferences
import com.aether.x.data.DeviceId
import com.aether.x.data.LicenseRepository
import com.aether.x.data.LicenseResult
import com.aether.x.data.PaymentOrder
import com.aether.x.data.PaymentRejected
import com.aether.x.data.PaymentRepository
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MembershipUiStatus { CHECKING, INACTIVE, ACTIVE, EXPIRED }

enum class ActivationStage { CHECKING_GUARD, CONNECTING, VERIFYING }

/** Tahap pembelian di dalam aplikasi. */
sealed interface PurchaseState {
    data object Preparing : PurchaseState
    data class Paying(val link: String) : PurchaseState

    /** Kode utuh ditampilkan sekali di sini supaya pembeli bisa menyimpannya. */
    data class Done(val key: String) : PurchaseState
    data class Failed(val message: Int) : PurchaseState
}

class MembershipViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = AetherXPreferences(application)
    private val licenseRepository = LicenseRepository(application)

    private val attemptGuard = LicenseAttemptGuard(preferences)

    val deviceId: String = DeviceId.read(application)

    private val _status = MutableStateFlow(MembershipUiStatus.CHECKING)
    val status: StateFlow<MembershipUiStatus> = _status.asStateFlow()

    private val _expiresAtMillis = MutableStateFlow<Long?>(null)
    val expiresAtMillis: StateFlow<Long?> = _expiresAtMillis.asStateFlow()

    /**
     * Kunci lisensi yang SUDAH DISAMARKAN untuk ditampilkan (4 awal + 4 akhir). Kunci utuh tidak
     * pernah keluar dari ViewModel ke UI.
     */
    val maskedKey: StateFlow<String?> = preferences.preferences
        .map { prefs -> prefs.licenseKey?.takeIf { it.isNotBlank() }?.let(::maskLicenseKey) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _keyInput = MutableStateFlow("")
    val keyInput: StateFlow<String> = _keyInput.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _activationStage = MutableStateFlow(ActivationStage.CHECKING_GUARD)
    val activationStage: StateFlow<ActivationStage> = _activationStage.asStateFlow()

    private val payments = PaymentRepository(application)
    private var purchaseJob: Job? = null

    /** Null berarti layar bayar tertutup; pengecekannya tetap berjalan sampai tagihan selesai. */
    private val _purchase = MutableStateFlow<PurchaseState?>(null)
    val purchase: StateFlow<PurchaseState?> = _purchase.asStateFlow()

    val canPayInApp: Boolean = payments.available

    init {
        // Pembayaran yang lunas setelah aplikasi ditutup diselesaikan di sini.
        payments.pendingOrderId?.takeIf { payments.available }?.let { id ->
            purchaseJob = viewModelScope.launch { awaitPayment(id) }
        }

        viewModelScope.launch {
            preferences.preferences
                .map { it.licenseKey }
                .distinctUntilChanged()
                .collectLatest { key -> observeLicenseStatus(key) }
        }
    }

    private suspend fun observeLicenseStatus(key: String?) {
        if (key.isNullOrBlank()) {
            _status.value = MembershipUiStatus.INACTIVE
            _expiresAtMillis.value = null
            return
        }

        _status.value = MembershipUiStatus.CHECKING
        licenseRepository.observe(key).collectLatest { result ->

            val previousStatus = _status.value
            when (result) {
                is LicenseResult.Valid -> {
                    preferences.setLicenseCache(key, result.expiresAtMillis)
                    _status.value = MembershipUiStatus.ACTIVE
                    _expiresAtMillis.value = result.expiresAtMillis
                }
                is LicenseResult.Expired -> {
                    preferences.clearLicenseCache()
                    _status.value = MembershipUiStatus.EXPIRED
                    _expiresAtMillis.value = result.expiredAtMillis
                    if (previousStatus == MembershipUiStatus.ACTIVE) {
                        notifyLicenseChanged(R.string.notif_license_expired_text)
                    }
                }
                LicenseResult.Revoked, LicenseResult.BoundToOtherDevice, LicenseResult.NotFound -> {
                    preferences.clearLicenseCache()
                    _status.value = MembershipUiStatus.INACTIVE
                    _expiresAtMillis.value = null
                    if (previousStatus == MembershipUiStatus.ACTIVE) {
                        notifyLicenseChanged(R.string.notif_license_revoked_text)
                    }
                }
                LicenseResult.Unofficial -> {
                    _status.value = MembershipUiStatus.INACTIVE
                    _expiresAtMillis.value = null
                    _errorMessage.value = appString(R.string.membership_key_error_unofficial)
                }
                LicenseResult.NetworkError -> {
                    // Server verification failed: do not keep presenting a cached membership as live.
                    _status.value = MembershipUiStatus.INACTIVE
                    _expiresAtMillis.value = null
                    // Keep the entered key so the server observer can retry on its next cycle.
                }
                is LicenseResult.RateLimited -> {
                    // Jalur observe() memanggil revalidateLicense yang TIDAK
                    // dikenai rate limit server (lihat KDoc
                    // revalidateLicense.ts) — kalau tetap muncul di sini,
                    // kemungkinan besar transient (mis. proxy/NAT berbagi
                    // App Check dengan device lain yang sedang brute force).
                    // Jangan ubah status yang sudah ada (biarkan status
                    // ACTIVE lama tetap dipercaya sampai polling berikutnya
                    // berhasil), supaya pengguna sah tidak tiba-tiba
                    // ter-downgrade ke INACTIVE akibat gangguan sesaat ini.
                }
            }
        }
    }

    private fun notifyLicenseChanged(textRes: Int) {
        val app = getApplication<Application>()
        AetherXNotifier.notify(
            context = app,
            kind = AetherXNotifier.NotificationKind.GENERAL,
            title = app.getString(R.string.notif_license_changed_title),
            text = app.getString(textRes),
        )
    }

    fun logout() {
        viewModelScope.launch {
            preferences.clearLicenseCache()
        }
    }

    fun buy() {
        // Dicek sebelum membayar, karena APK modifikasi tidak bisa mengaktifkan lisensi.
        if (LicenseVault.isModified(getApplication())) {
            _purchase.value = PurchaseState.Failed(R.string.membership_key_error_unofficial)
            return
        }
        purchaseJob?.cancel()
        _purchase.value = PurchaseState.Preparing
        purchaseJob = viewModelScope.launch {
            try {
                // Tagihan lama yang ternyata sudah dibayar diselesaikan dulu, supaya tidak ditagih dua kali.
                val order = paidPending() ?: payments.createOrder()
                if (order.link != null) _purchase.value = PurchaseState.Paying(order.link)
                awaitPayment(order.id)
            } catch (e: PaymentRejected) {
                fail(if (e.code == "test_mode") R.string.purchase_error_test_mode else R.string.purchase_error_rejected)
            } catch (_: IOException) {
                fail(R.string.purchase_error_network)
            }
        }
    }

    fun closePurchase() {
        if (_purchase.value is PurchaseState.Preparing) purchaseJob?.cancel()
        _purchase.value = null
    }

    private fun fail(message: Int) {
        if (_purchase.value != null) _purchase.value = PurchaseState.Failed(message)
    }

    private suspend fun paidPending(): PaymentOrder? {
        val id = payments.pendingOrderId ?: return null
        return try {
            payments.order(id).takeIf { it.status == PaymentOrder.Status.PAID }
        } catch (_: PaymentRejected) {
            null
        }
    }

    private suspend fun awaitPayment(orderId: String) {
        while (true) {
            try {
                val order = payments.order(orderId)
                when (order.status) {
                    PaymentOrder.Status.PAID -> if (order.key != null && activatePurchased(order.key)) return
                    // ID-nya tetap disimpan: uang yang masuk terlambat masih diproses saat dicek lagi.
                    PaymentOrder.Status.EXPIRED -> {
                        fail(R.string.purchase_error_expired)
                        return
                    }
                    PaymentOrder.Status.PENDING -> Unit
                }
            } catch (_: PaymentRejected) {
                payments.pendingOrderId = null
                fail(R.string.purchase_error_rejected)
                return
            } catch (_: IOException) {
                // Koneksi sering terputus saat berpindah ke aplikasi e-wallet; coba lagi.
            }
            delay(PAYMENT_POLL_MILLIS)
        }
    }

    /** Server sudah mengikat kode ke perangkat ini; lewat [LicenseRepository] supaya tetap diverifikasi. */
    private suspend fun activatePurchased(key: String): Boolean {
        val result = licenseRepository.activate(key) as? LicenseResult.Valid ?: return false
        preferences.setLicenseCache(key, result.expiresAtMillis)
        payments.pendingOrderId = null
        _status.value = MembershipUiStatus.ACTIVE
        _expiresAtMillis.value = result.expiresAtMillis
        _errorMessage.value = null
        _purchase.value = PurchaseState.Done(key)
        return true
    }

    fun setKeyInput(value: String) {

        _keyInput.value = value
        _errorMessage.value = null
    }

    fun activate() {
        val key = _keyInput.value.trim()
        if (key.isEmpty()) {
            _errorMessage.value = appString(R.string.membership_key_error_empty)
            return
        }
        _errorMessage.value = null
        _isSubmitting.value = true
        _activationStage.value = ActivationStage.CHECKING_GUARD
        viewModelScope.launch {

            when (val guardCheck = attemptGuard.checkBeforeAttempt()) {
                is AttemptGuardResult.Locked -> {
                    _activationStage.value = ActivationStage.CHECKING_GUARD
                    _errorMessage.value = appString(R.string.membership_key_error_locked)
                        .format(guardCheck.remainingSeconds)
                    _isSubmitting.value = false
                    return@launch
                }
                AttemptGuardResult.Allowed -> Unit
            }

            _activationStage.value = ActivationStage.CONNECTING

            when (val result = licenseRepository.activate(key)) {
                is LicenseResult.Valid -> {

                    _activationStage.value = ActivationStage.VERIFYING
                    preferences.setLicenseCache(key, result.expiresAtMillis)
                    attemptGuard.recordSuccess()
                    _status.value = MembershipUiStatus.ACTIVE
                    _expiresAtMillis.value = result.expiresAtMillis
                    _keyInput.value = ""
                }
                is LicenseResult.Expired -> {
                    _activationStage.value = ActivationStage.VERIFYING
                    attemptGuard.recordFailure()
                    _errorMessage.value = appString(R.string.membership_key_error_expired)
                }
                LicenseResult.Revoked -> {
                    _activationStage.value = ActivationStage.VERIFYING
                    attemptGuard.recordFailure()
                    _errorMessage.value = appString(R.string.membership_key_error_revoked)
                }
                LicenseResult.BoundToOtherDevice -> {
                    _activationStage.value = ActivationStage.VERIFYING
                    attemptGuard.recordFailure()
                    _errorMessage.value = appString(R.string.membership_key_error_bound)
                }
                LicenseResult.NotFound -> {

                    _activationStage.value = ActivationStage.VERIFYING
                    attemptGuard.recordFailure()
                    _errorMessage.value = appString(R.string.membership_key_error_not_found)
                }
                LicenseResult.Unofficial -> {
                    _activationStage.value = ActivationStage.CHECKING_GUARD
                    _errorMessage.value = appString(R.string.membership_key_error_unofficial)
                }
                LicenseResult.NetworkError -> {

                    _activationStage.value = ActivationStage.CHECKING_GUARD
                    _errorMessage.value = appString(R.string.membership_key_error_network)
                }
                is LicenseResult.RateLimited -> {
                    // Rate limit SERVER-SIDE (lihat rateLimiter.ts) — beda
                    // dari attemptGuard.checkBeforeAttempt() di atas yang
                    // hanya lapisan client (UX cepat, bisa di-bypass).
                    // Kalau server yang menolak, itu berarti guard client
                    // entah tidak sinkron atau dilewati — tetap tampilkan
                    // pesan yang sama ke pengguna untuk konsistensi, dan
                    // catat sebagai percobaan gagal juga di guard client
                    // supaya kedua lapisan sinkron kembali.
                    attemptGuard.recordFailure()
                    _errorMessage.value = appString(R.string.membership_key_error_locked)
                        .format(result.remainingSeconds)
                }
            }
            _isSubmitting.value = false
        }
    }

    private companion object {
        const val PAYMENT_POLL_MILLIS = 5_000L
    }

    private fun appString(resId: Int): String = getApplication<Application>().getString(resId)

    private fun maskLicenseKey(key: String): String {
        val k = key.trim()
        return if (k.length <= 8) "\u2022\u2022\u2022\u2022" else k.take(4) + "\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022" + k.takeLast(4)
    }
}
