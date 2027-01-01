package com.aether.x.core.kernel

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class KernelConfig(
    val applyOnBoot: Boolean = false,
    /** Aktif setelah HP mati mendadak sesaat sesudah setelan dipasang; semua pemulihan boot berhenti. */
    val safeMode: Boolean = false,
    val trialEnabled: Boolean = true,
    /** Nilai kernel yang dipertahankan pengguna: path -> nilai. */
    val saved: Map<String, String> = emptyMap(),
    val zramBytes: Long = 0L,
    val zramAlgorithm: String = "",

    val chargeLimitEnabled: Boolean = false,
    val chargeLimit: Int = 80,
    val chargeHotEnabled: Boolean = false,
    val chargeHotLimit: Int = 42,
    /** 0 = tidak dibatasi. */
    val chargeCurrentMa: Int = 0,
    val chargeCurrentOriginalUa: Long = 0L,
    val chargeSwitch: String = "",

    val autoEnabled: Boolean = false,
    val autoHot: KernelPreset? = KernelPreset.BATTERY_SAVER,
    val autoHotLimit: Int = 43,
    val autoLow: KernelPreset? = KernelPreset.BATTERY_SAVER,
    val autoLowLimit: Int = 20,
    val autoScreenOff: KernelPreset? = KernelPreset.BATTERY_SAVER,
    val autoCharging: KernelPreset? = null,
    /** Preset mengikuti FPS dan suhu selama game berjalan; tidak bergantung pada [autoEnabled]. */
    val autoGame: Boolean = false,
    val autoGameHeat: Int = 43,
    /** Keadaan berjalan profil otomatis, disimpan supaya nilai asal tidak hilang bila layanan dimulai ulang. */
    val autoActive: KernelPreset? = null,
    val autoBase: Map<String, String> = emptyMap(),
    val autoBootId: String = "",
) {
    val chargeControlActive: Boolean get() = chargeLimitEnabled || chargeHotEnabled || chargeCurrentMa > 0
    val needsServiceAtBoot: Boolean get() = applyOnBoot || autoEnabled || autoGame || chargeControlActive
}

class KernelConfigStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("aetherx_kernel", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(load())
    val config: StateFlow<KernelConfig> = _config.asStateFlow()

    @Synchronized
    fun update(transform: (KernelConfig) -> KernelConfig) {
        val next = transform(_config.value)
        if (next == _config.value) return
        _config.value = next
        // commit(): nilai harus sudah di disk kalau HP mati tepat sesudah ini.
        prefs.edit().putString(KEY, encode(next)).commit()
    }

    /** Simpan nilai yang dipertahankan. Bila profil otomatis aktif, nilai ini juga jadi nilai asalnya. */
    fun remember(writes: List<KernelWrite>) {
        if (writes.isEmpty()) return
        update { c ->
            val saved = LinkedHashMap(c.saved)
            writes.forEach { saved.remove(it.path); saved[it.path] = it.value }
            val base = if (c.autoActive == null) c.autoBase else c.autoBase + writes.associate { it.path to it.value }
            c.copy(saved = saved, autoBase = base)
        }
    }

    private fun load(): KernelConfig =
        runCatching { decode(JSONObject(prefs.getString(KEY, "{}") ?: "{}")) }.getOrDefault(KernelConfig())

    private fun encode(c: KernelConfig): String = JSONObject().apply {
        put("applyOnBoot", c.applyOnBoot)
        put("safeMode", c.safeMode)
        put("trialEnabled", c.trialEnabled)
        put("saved", JSONObject(c.saved))
        put("zramBytes", c.zramBytes)
        put("zramAlgorithm", c.zramAlgorithm)
        put("chargeLimitEnabled", c.chargeLimitEnabled)
        put("chargeLimit", c.chargeLimit)
        put("chargeHotEnabled", c.chargeHotEnabled)
        put("chargeHotLimit", c.chargeHotLimit)
        put("chargeCurrentMa", c.chargeCurrentMa)
        put("chargeCurrentOriginalUa", c.chargeCurrentOriginalUa)
        put("chargeSwitch", c.chargeSwitch)
        put("autoEnabled", c.autoEnabled)
        put("autoHot", c.autoHot?.name.orEmpty())
        put("autoHotLimit", c.autoHotLimit)
        put("autoLow", c.autoLow?.name.orEmpty())
        put("autoLowLimit", c.autoLowLimit)
        put("autoScreenOff", c.autoScreenOff?.name.orEmpty())
        put("autoCharging", c.autoCharging?.name.orEmpty())
        put("autoGame", c.autoGame)
        put("autoGameHeat", c.autoGameHeat)
        put("autoActive", c.autoActive?.name.orEmpty())
        put("autoBase", JSONObject(c.autoBase))
        put("autoBootId", c.autoBootId)
    }.toString()

    private fun decode(o: JSONObject): KernelConfig {
        val d = KernelConfig()
        fun preset(key: String, default: KernelPreset?): KernelPreset? =
            if (!o.has(key)) default else KernelPreset.entries.firstOrNull { it.name == o.optString(key) }
        fun map(key: String): Map<String, String> {
            val m = o.optJSONObject(key) ?: return emptyMap()
            return buildMap { m.keys().forEach { put(it, m.optString(it)) } }
        }
        return KernelConfig(
            applyOnBoot = o.optBoolean("applyOnBoot", d.applyOnBoot),
            safeMode = o.optBoolean("safeMode", d.safeMode),
            trialEnabled = o.optBoolean("trialEnabled", d.trialEnabled),
            saved = map("saved"),
            zramBytes = o.optLong("zramBytes", 0L),
            zramAlgorithm = o.optString("zramAlgorithm", ""),
            chargeLimitEnabled = o.optBoolean("chargeLimitEnabled", false),
            chargeLimit = o.optInt("chargeLimit", d.chargeLimit),
            chargeHotEnabled = o.optBoolean("chargeHotEnabled", false),
            chargeHotLimit = o.optInt("chargeHotLimit", d.chargeHotLimit),
            chargeCurrentMa = o.optInt("chargeCurrentMa", 0),
            chargeCurrentOriginalUa = o.optLong("chargeCurrentOriginalUa", 0L),
            chargeSwitch = o.optString("chargeSwitch", ""),
            autoEnabled = o.optBoolean("autoEnabled", false),
            autoHot = preset("autoHot", d.autoHot),
            autoHotLimit = o.optInt("autoHotLimit", d.autoHotLimit),
            autoLow = preset("autoLow", d.autoLow),
            autoLowLimit = o.optInt("autoLowLimit", d.autoLowLimit),
            autoScreenOff = preset("autoScreenOff", d.autoScreenOff),
            autoCharging = preset("autoCharging", d.autoCharging),
            autoGame = o.optBoolean("autoGame", false),
            autoGameHeat = o.optInt("autoGameHeat", d.autoGameHeat),
            autoActive = preset("autoActive", null),
            autoBase = map("autoBase"),
            autoBootId = o.optString("autoBootId", ""),
        )
    }

    companion object {
        private const val KEY = "config_json"

        @Volatile
        private var instance: KernelConfigStore? = null

        fun get(context: Context): KernelConfigStore =
            instance ?: synchronized(this) { instance ?: KernelConfigStore(context).also { instance = it } }
    }
}
