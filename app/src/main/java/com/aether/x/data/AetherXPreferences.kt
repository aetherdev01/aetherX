package com.aether.x.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aether.x.core.security.LicenseVault
import com.aether.x.core.security.TrustedClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "aetherx_prefs")

/**
 * Daftar ID card Dashboard yang valid. Kartu baru otomatis disisipkan pada
 * posisi default-nya untuk tetap mempertahankan urutan custom milik pengguna.
 */
private val DEFAULT_DASHBOARD_CARD_ORDER = listOf(
    "android", "hardware", "temperature", "battery", "battery_temperature",
    "root_access", "ram", "storage", "system_details", "recent_games", "game_monitor",
)

enum class DarkModePref { SYSTEM, LIGHT, DARK }

/**
 * v3.6 — preset warna aksen tema. Nilai disimpan sebagai ARGB Long (bukan
 * Compose Color) supaya layer data tidak bergantung pada Compose. Tiap
 * preset punya varian terang (kontras aman di atas putih) dan gelap.
 * Default GRAPHITE: aksen abu-abu netral dengan kontras yang sesuai untuk tema terang dan gelap.
 */
enum class AccentPreset(val label: String, val lightArgb: Long, val darkArgb: Long) {
    // Preset baru untuk palet AetherX; nilai lama tetap dipertahankan agar
    // preferensi pengguna dari versi sebelumnya tetap kompatibel.
    SAGE("Sage", 0xFFB4DE9F, 0xFFB4DE9F),
    SKY("Sky", 0xFF3A5A1C, 0xFFB1D18A),
    LAVENDER("Lavender", 0xFF7662C8, 0xFFB4A7FF),
    ROSE("Rose", 0xFFD6336C, 0xFFF783AC),
    AMBER("Amber", 0xFFC77700, 0xFFF2B84E),
    ORCHID("Orchid", 0xFF7048E8, 0xFFA78BFA),
    CORAL("Coral", 0xFFE8590C, 0xFFFF9A5C),
    OCEAN("Ocean", 0xFF1C7ED6, 0xFF5AA9FF),
    MINT("Mint", 0xFF0CA678, 0xFF4ADE9F),
    GRAPHITE("Graphite", 0xFF343A40, 0xFFCED4DA),
}

/** v3.6 — pilihan font UI. POPPINS = font bawaan app (res/font), sisanya font sistem. */
enum class AppFont(val label: String) {
    POPPINS("Poppins"),
    SYSTEM("Sistem"),
    SERIF("Serif"),
    MONO("Mono"),
    CASUAL("Casual"),
}

/** v3.6 — gaya card: kaca transparan, solid, hanya garis tepi, atau tonal berwarna aksen. */
enum class CardStyle(val label: String) {
    GLASS("Kaca"),
    SOLID("Solid"),
    OUTLINE("Garis"),
    SOFT("Lembut"),
}

enum class CrosshairStyle { CROSS, DOT, CIRCLE, CIRCLE_DOT, PLUS_GAP, X_SHAPE, CROSS_DOT, T_SHAPE, DIAMOND, SQUARE, CHEVRON, DOUBLE_RING, PLUS, BULLET, CIRCLE_PLUS, TICK_CROSS, CIRCLE_DOT_TICKS, CIRCLE_CROSS_TICKS }

enum class FpsMonitorStyle { ROG, CLASSIC }

data class AppPreferences(
    val onboardingCompleted: Boolean = false,

    val darkModePref: DarkModePref = DarkModePref.LIGHT,

    val accentPreset: AccentPreset = AccentPreset.SKY,
    /** Optional user-selected ARGB accent; null means use the selected preset. */
    val customAccentArgb: Long? = null,
    val appFont: AppFont = AppFont.SYSTEM,
    val cardStyle: CardStyle = CardStyle.GLASS,
    /** 0..100 — kekuatan blur/kaca (navbar, dialog, transparansi card). */
    val blurStrength: Int = 18,
    /** 0..100 — kekuatan tampilan kaca/tint, terpisah dari blur. */
    val liquidGlassLevel: Int = 0,
    val hapticsEnabled: Boolean = true,
    val reduceMotionEnabled: Boolean = false,
    val lowEndMode: Boolean = false,


    val dpiValue: Int = -1,
    val widthValue: Int = -1,
    val touchBoostEnabled: Boolean = false,
    val forceMaxRefreshRate: Boolean = false,
    val gameModeEnabled: Boolean = false,
    val cpuGovernor: CpuGovernor = CpuGovernor.UNIVERSAL,
    val ramPriorityMode: Boolean = false,
    val thermalThrottleOverride: Boolean = false,
    val gpuPerformanceMode: Boolean = false,
    val ioSchedulerBoost: Boolean = false,
    val vmHeapBoost: Boolean = false,
    val animationSpeed: AnimationSpeed = AnimationSpeed.DEFAULT,
    val extraTweaks: Set<ExtraTweak> = emptySet(),
    val dozeDisabled: Boolean = false,
    val crosshairEnabled: Boolean = false,
    val crosshairStyle: CrosshairStyle = CrosshairStyle.CROSS,
    val crosshairColor: Long = 0xFF00FF66,
    val crosshairSize: Int = 32,
    val crosshairRotationDegrees: Int = 0,
    val crosshairOffsetX: Int = 0,
    val crosshairOffsetY: Int = 0,

    val crosshairPositionLocked: Boolean = false,
    val fpsMonitorEnabled: Boolean = false,
    val fpsMonitorStyle: FpsMonitorStyle = FpsMonitorStyle.CLASSIC,

    val fpsMonitorOffsetX: Int = 0,
    val fpsMonitorOffsetY: Int = 0,
    val licenseKey: String? = null,

    val licenseExpiresAtMillis: Long? = null,

    /** Kapan server terakhir mengesahkan lisensi; null bila segel cache hilang atau tidak cocok. */
    val licenseVerifiedAtMillis: Long? = null,

    val gameProfiles: Map<String, GameProfile> = emptyMap(),

    val activeGameProfilePackage: String? = null,

    val lastPlayedGamePackage: String? = null,
    val lastPlayedGameAtMillis: Long? = null,
    /** Daftar paket game terbaru yang dibuka lewat AetherX (paling baru lebih dulu). */
    val recentGamePackages: List<String> = emptyList(),

    val dashboardCardOrder: List<String> = DEFAULT_DASHBOARD_CARD_ORDER,

    val lastSeenChangelogVersionCode: Int = 0,

    /** yyyyMMdd klaim bonus harian terakhir (zona waktu device), null = belum pernah. */
    val dailyBonusLastDate: String? = null,
    /** Jumlah hari beruntun klaim bonus harian. */
    val dailyBonusStreak: Int = 0,
) {

    val isMembershipActive: Boolean
        get() {
            val verifiedAt = licenseVerifiedAtMillis ?: return false
            val now = TrustedClock.now()
            return licenseKey != null && (licenseExpiresAtMillis ?: 0L) > now &&
                now in (verifiedAt - LICENSE_CLOCK_TOLERANCE_MILLIS)..(verifiedAt + LICENSE_OFFLINE_GRACE_MILLIS)
        }
}

/** Jam HP yang mundur lebih dari ini dianggap diubah. */
private const val LICENSE_CLOCK_TOLERANCE_MILLIS = 60 * 60 * 1_000L

/** Lama status member bertahan tanpa pemeriksaan server. */
private const val LICENSE_OFFLINE_GRACE_MILLIS = 3 * 24 * 60 * 60 * 1_000L

/** Cache yang masih sama tidak ditulis ulang lebih sering dari ini. */
private const val LICENSE_RESEAL_MILLIS = 60 * 60 * 1_000L

class AetherXPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DARK_MODE = stringPreferencesKey("dark_mode_pref")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CUSTOM_ACCENT_ARGB = longPreferencesKey("custom_accent_argb")
        val APP_FONT = stringPreferencesKey("app_font")
        val CARD_STYLE = stringPreferencesKey("card_style")
        val BLUR_STRENGTH = intPreferencesKey("blur_strength")
        val LIQUID_GLASS_LEVEL = intPreferencesKey("liquid_glass_level")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val REDUCE_MOTION_ENABLED = booleanPreferencesKey("reduce_motion_enabled")
        val LOW_END_MODE = booleanPreferencesKey("low_end_mode")
        val DPI_VALUE = intPreferencesKey("dpi_value")
        val WIDTH_VALUE = intPreferencesKey("width_value")
        // Tweak yang sudah dihapus; kuncinya hanya dibaca untuk memulihkan perangkat pengguna lama.
        val REMOVED_POINTER_SPEED = intPreferencesKey("pointer_speed")
        val REMOVED_ROTATION_LOCK = booleanPreferencesKey("rotation_lock_enabled")
        val TOUCH_BOOST = booleanPreferencesKey("touch_boost_enabled")
        val FORCE_REFRESH = booleanPreferencesKey("force_max_refresh_rate")
        val GAME_MODE = booleanPreferencesKey("game_mode_enabled")

        val CPU_GOVERNOR = stringPreferencesKey("cpu_governor")
        val RAM_PRIORITY_MODE = booleanPreferencesKey("ram_priority_mode")

        val THERMAL_THROTTLE_OVERRIDE = booleanPreferencesKey("thermal_throttle_override")
        val GPU_PERFORMANCE_MODE = booleanPreferencesKey("gpu_performance_mode")

        val IO_SCHEDULER_BOOST = booleanPreferencesKey("io_scheduler_boost")
        val VM_HEAP_BOOST = booleanPreferencesKey("vm_heap_boost")
        val ANIMATION_SPEED = stringPreferencesKey("animation_speed")
        val EXTRA_TWEAKS = stringSetPreferencesKey("extra_tweaks")
        val DOZE_DISABLED = booleanPreferencesKey("doze_disabled")

        val REFRESH_TARGET = floatPreferencesKey("refresh_target_hz")

        val CROSSHAIR_ENABLED = booleanPreferencesKey("crosshair_enabled")
        val CROSSHAIR_STYLE = stringPreferencesKey("crosshair_style")
        val CROSSHAIR_COLOR = longPreferencesKey("crosshair_color")
        val CROSSHAIR_SIZE = intPreferencesKey("crosshair_size")
        val CROSSHAIR_ROTATION = intPreferencesKey("crosshair_rotation_degrees")
        val CROSSHAIR_OFFSET_X = intPreferencesKey("crosshair_offset_x")
        val CROSSHAIR_OFFSET_Y = intPreferencesKey("crosshair_offset_y")
        val CROSSHAIR_POSITION_LOCKED = booleanPreferencesKey("crosshair_position_locked")

        val FPS_MONITOR_ENABLED = booleanPreferencesKey("fps_monitor_enabled")
        val FPS_MONITOR_STYLE = stringPreferencesKey("fps_monitor_style")
        val FPS_MONITOR_OFFSET_X = intPreferencesKey("fps_monitor_offset_x")
        val FPS_MONITOR_OFFSET_Y = intPreferencesKey("fps_monitor_offset_y")

        val USER_ID = stringPreferencesKey("user_id")

        val USER_ID_SYNCED = booleanPreferencesKey("user_id_synced")

        val LICENSE_KEY = stringPreferencesKey("license_key")
        val LICENSE_EXPIRES_AT_MILLIS = longPreferencesKey("license_expires_at_millis")

        val LICENSE_VERIFIED_AT_MILLIS = longPreferencesKey("license_verified_at_millis")
        val LICENSE_SEAL = stringPreferencesKey("license_seal")

        val LICENSE_FAILED_ATTEMPT_COUNT = intPreferencesKey("license_failed_attempt_count")

        val LICENSE_ATTEMPT_WINDOW_START_MILLIS = longPreferencesKey("license_attempt_window_start_millis")

        val LICENSE_LOCKOUT_UNTIL_MILLIS = longPreferencesKey("license_lockout_until_millis")

        val GAME_PROFILES_JSON = stringPreferencesKey("game_profiles_json")
        val ACTIVE_GAME_PROFILE_PACKAGE = stringPreferencesKey("active_game_profile_package")

        val REWARD_QUOTA_JSON = stringPreferencesKey("reward_quota_json")

        val LAST_PLAYED_GAME_PACKAGE = stringPreferencesKey("last_played_game_package")
        val LAST_PLAYED_GAME_AT_MILLIS = longPreferencesKey("last_played_game_at_millis")
        val RECENT_GAME_PACKAGES = stringPreferencesKey("recent_game_packages")

        val DASHBOARD_CARD_ORDER = stringPreferencesKey("dashboard_card_order")
        val DASHBOARD_CARD_ORDER_LAYOUT_VERSION = intPreferencesKey("dashboard_card_order_layout_version")

        val LAST_SEEN_CHANGELOG_VERSION_CODE = intPreferencesKey("last_seen_changelog_version_code")

        val DAILY_BONUS_LAST_DATE = stringPreferencesKey("daily_bonus_last_date")
        val DAILY_BONUS_STREAK = intPreferencesKey("daily_bonus_streak")
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,

            darkModePref = runCatching { DarkModePref.valueOf(prefs[Keys.DARK_MODE] ?: "") }
                .getOrDefault(DarkModePref.LIGHT),
            accentPreset = runCatching { AccentPreset.valueOf(prefs[Keys.ACCENT_PRESET] ?: "") }
                .getOrDefault(AccentPreset.SKY),
            customAccentArgb = prefs[Keys.CUSTOM_ACCENT_ARGB],
            appFont = runCatching { AppFont.valueOf(prefs[Keys.APP_FONT] ?: "") }
                .getOrDefault(AppFont.SYSTEM),
            cardStyle = runCatching { CardStyle.valueOf(prefs[Keys.CARD_STYLE] ?: "") }
                .getOrDefault(CardStyle.GLASS),
            blurStrength = (prefs[Keys.BLUR_STRENGTH] ?: 18).coerceIn(0, 100),
            liquidGlassLevel = (prefs[Keys.LIQUID_GLASS_LEVEL] ?: 0).coerceIn(0, 100),
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            reduceMotionEnabled = prefs[Keys.REDUCE_MOTION_ENABLED] ?: false,
            lowEndMode = prefs[Keys.LOW_END_MODE] ?: false,
            dpiValue = prefs[Keys.DPI_VALUE] ?: -1,
            widthValue = prefs[Keys.WIDTH_VALUE] ?: -1,
            touchBoostEnabled = prefs[Keys.TOUCH_BOOST] ?: false,
            forceMaxRefreshRate = prefs[Keys.FORCE_REFRESH] ?: false,
            gameModeEnabled = prefs[Keys.GAME_MODE] ?: false,
            cpuGovernor = prefs[Keys.CPU_GOVERNOR]
                ?.let { runCatching { CpuGovernor.valueOf(it) }.getOrNull() }
                ?: CpuGovernor.UNIVERSAL,
            ramPriorityMode = prefs[Keys.RAM_PRIORITY_MODE] ?: false,
            thermalThrottleOverride = prefs[Keys.THERMAL_THROTTLE_OVERRIDE] ?: false,
            gpuPerformanceMode = prefs[Keys.GPU_PERFORMANCE_MODE] ?: false,
            ioSchedulerBoost = prefs[Keys.IO_SCHEDULER_BOOST] ?: false,
            vmHeapBoost = prefs[Keys.VM_HEAP_BOOST] ?: false,
            animationSpeed = AnimationSpeed.entries.firstOrNull { it.name == prefs[Keys.ANIMATION_SPEED] } ?: AnimationSpeed.DEFAULT,
            extraTweaks = prefs[Keys.EXTRA_TWEAKS].orEmpty().let { ids -> ExtraTweak.entries.filter { it.id in ids }.toSet() },
            dozeDisabled = prefs[Keys.DOZE_DISABLED] ?: false,
            crosshairEnabled = prefs[Keys.CROSSHAIR_ENABLED] ?: false,
            crosshairStyle = prefs[Keys.CROSSHAIR_STYLE]
                ?.let { runCatching { CrosshairStyle.valueOf(it) }.getOrNull() }
                ?: CrosshairStyle.CROSS,
            crosshairColor = prefs[Keys.CROSSHAIR_COLOR] ?: 0xFF00FF66,
            crosshairSize = prefs[Keys.CROSSHAIR_SIZE] ?: 32,
            crosshairRotationDegrees = prefs[Keys.CROSSHAIR_ROTATION] ?: 0,
            crosshairOffsetX = prefs[Keys.CROSSHAIR_OFFSET_X] ?: 0,
            crosshairOffsetY = prefs[Keys.CROSSHAIR_OFFSET_Y] ?: 0,
            crosshairPositionLocked = prefs[Keys.CROSSHAIR_POSITION_LOCKED] ?: false,
            fpsMonitorEnabled = prefs[Keys.FPS_MONITOR_ENABLED] ?: false,
            fpsMonitorStyle = prefs[Keys.FPS_MONITOR_STYLE]
                ?.let { runCatching { FpsMonitorStyle.valueOf(it) }.getOrNull() }
                ?: FpsMonitorStyle.CLASSIC,
            fpsMonitorOffsetX = prefs[Keys.FPS_MONITOR_OFFSET_X] ?: 0,
            fpsMonitorOffsetY = prefs[Keys.FPS_MONITOR_OFFSET_Y] ?: 0,
            licenseKey = prefs[Keys.LICENSE_KEY],
            licenseExpiresAtMillis = prefs[Keys.LICENSE_EXPIRES_AT_MILLIS],
            licenseVerifiedAtMillis = sealedVerifiedAt(prefs),
            gameProfiles = GameProfileSerializer.deserialize(prefs[Keys.GAME_PROFILES_JSON]),
            activeGameProfilePackage = prefs[Keys.ACTIVE_GAME_PROFILE_PACKAGE],
            lastPlayedGamePackage = prefs[Keys.LAST_PLAYED_GAME_PACKAGE],
            lastPlayedGameAtMillis = prefs[Keys.LAST_PLAYED_GAME_AT_MILLIS],
            recentGamePackages = prefs[Keys.RECENT_GAME_PACKAGES]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.distinct()
                ?.take(8)
                ?: emptyList(),
            dashboardCardOrder = prefs[Keys.DASHBOARD_CARD_ORDER]
                ?.split(",")
                ?.filter { it.isNotBlank() && it in DEFAULT_DASHBOARD_CARD_ORDER }
                ?.distinct()
                ?.let { stored ->
                    val merged = stored.toMutableList()
                    DEFAULT_DASHBOARD_CARD_ORDER.forEachIndexed { i, id ->
                        if (id !in merged) merged.add(i.coerceAtMost(merged.size), id)
                    }
                    merged.toList()
                }
                ?.takeIf { it.isNotEmpty() }
                ?: DEFAULT_DASHBOARD_CARD_ORDER,
            lastSeenChangelogVersionCode = prefs[Keys.LAST_SEEN_CHANGELOG_VERSION_CODE] ?: 0,
            dailyBonusLastDate = prefs[Keys.DAILY_BONUS_LAST_DATE],
            dailyBonusStreak = prefs[Keys.DAILY_BONUS_STREAK] ?: 0,
        )
    }.distinctUntilChanged()

    suspend fun setOnboardingCompleted(value: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = value }
    }

    suspend fun setDarkModePref(value: DarkModePref) {
        context.dataStore.edit { it[Keys.DARK_MODE] = value.name }
    }

    suspend fun setAppFont(value: AppFont) {
        context.dataStore.edit { it[Keys.APP_FONT] = value.name }
    }

    suspend fun setCardStyle(value: CardStyle) {
        context.dataStore.edit { it[Keys.CARD_STYLE] = value.name }
    }

    suspend fun setBlurStrength(value: Int) {
        context.dataStore.edit { it[Keys.BLUR_STRENGTH] = value.coerceIn(0, 100) }
    }

    suspend fun setLiquidGlassLevel(value: Int) {
        context.dataStore.edit { it[Keys.LIQUID_GLASS_LEVEL] = value.coerceIn(0, 100) }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setReduceMotionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCE_MOTION_ENABLED] = enabled }
    }

    suspend fun setLowEndMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOW_END_MODE] = enabled
            if (enabled) {
                prefs[Keys.BLUR_STRENGTH] = 8
                prefs[Keys.LIQUID_GLASS_LEVEL] = 15
                prefs[Keys.REDUCE_MOTION_ENABLED] = true
            } else {
                prefs[Keys.BLUR_STRENGTH] = 18
                prefs[Keys.LIQUID_GLASS_LEVEL] = 0
                prefs[Keys.REDUCE_MOTION_ENABLED] = false
            }
        }
    }

    suspend fun saveTweakState(
        touchBoostEnabled: Boolean,
        forceMaxRefreshRate: Boolean,
        gameModeEnabled: Boolean,
        cpuGovernor: CpuGovernor = CpuGovernor.UNIVERSAL,
        ramPriorityMode: Boolean = false,
        thermalThrottleOverride: Boolean = false,
        gpuPerformanceMode: Boolean = false,
        ioSchedulerBoost: Boolean = false,
        vmHeapBoost: Boolean = false,
        dozeDisabled: Boolean = false,
        animationSpeed: AnimationSpeed = AnimationSpeed.DEFAULT,
        extraTweaks: Set<ExtraTweak> = emptySet(),
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOUCH_BOOST] = touchBoostEnabled
            prefs[Keys.FORCE_REFRESH] = forceMaxRefreshRate
            prefs[Keys.GAME_MODE] = gameModeEnabled
            prefs[Keys.CPU_GOVERNOR] = cpuGovernor.name
            prefs[Keys.RAM_PRIORITY_MODE] = ramPriorityMode
            prefs[Keys.THERMAL_THROTTLE_OVERRIDE] = thermalThrottleOverride
            prefs[Keys.GPU_PERFORMANCE_MODE] = gpuPerformanceMode
            prefs[Keys.IO_SCHEDULER_BOOST] = ioSchedulerBoost
            prefs[Keys.VM_HEAP_BOOST] = vmHeapBoost
            prefs[Keys.DOZE_DISABLED] = dozeDisabled
            prefs[Keys.ANIMATION_SPEED] = animationSpeed.name
            prefs[Keys.EXTRA_TWEAKS] = extraTweaks.map { it.id }.toSet()
        }
    }

    /** Tweak lama yang fiturnya sudah dihapus tetapi nilainya masih terpasang di perangkat. */
    data class RemovedTweaks(val pointerSpeed: Boolean, val rotationLock: Boolean) {
        val any: Boolean get() = pointerSpeed || rotationLock
    }

    suspend fun getRemovedTweaks(): RemovedTweaks {
        val prefs = context.dataStore.data.first()
        return RemovedTweaks(
            pointerSpeed = (prefs[Keys.REMOVED_POINTER_SPEED] ?: 0) != 0,
            rotationLock = prefs[Keys.REMOVED_ROTATION_LOCK] ?: false,
        )
    }

    suspend fun clearRemovedTweaks() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.REMOVED_POINTER_SPEED)
            prefs.remove(Keys.REMOVED_ROTATION_LOCK)
        }
    }

    suspend fun clearTweakState() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.DPI_VALUE)
            prefs.remove(Keys.WIDTH_VALUE)
            prefs[Keys.TOUCH_BOOST] = false
            prefs[Keys.FORCE_REFRESH] = false
            prefs[Keys.GAME_MODE] = false
            prefs[Keys.CPU_GOVERNOR] = CpuGovernor.UNIVERSAL.name
            prefs[Keys.RAM_PRIORITY_MODE] = false
            prefs[Keys.THERMAL_THROTTLE_OVERRIDE] = false
            prefs[Keys.GPU_PERFORMANCE_MODE] = false
            prefs[Keys.IO_SCHEDULER_BOOST] = false
            prefs[Keys.VM_HEAP_BOOST] = false
            prefs[Keys.DOZE_DISABLED] = false
            prefs.remove(Keys.ANIMATION_SPEED)
            prefs.remove(Keys.EXTRA_TWEAKS)
        }
    }

    suspend fun setCrosshairEnabled(value: Boolean) {
        context.dataStore.edit { it[Keys.CROSSHAIR_ENABLED] = value }
    }

    suspend fun saveCrosshairConfig(
        style: CrosshairStyle,
        color: Long,
        size: Int,
        rotationDegrees: Int,
        offsetX: Int,
        offsetY: Int,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CROSSHAIR_STYLE] = style.name
            prefs[Keys.CROSSHAIR_COLOR] = color
            prefs[Keys.CROSSHAIR_SIZE] = size
            prefs[Keys.CROSSHAIR_ROTATION] = rotationDegrees
            prefs[Keys.CROSSHAIR_OFFSET_X] = offsetX
            prefs[Keys.CROSSHAIR_OFFSET_Y] = offsetY
        }
    }

    suspend fun setCrosshairOffset(offsetX: Int, offsetY: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CROSSHAIR_OFFSET_X] = offsetX
            prefs[Keys.CROSSHAIR_OFFSET_Y] = offsetY
        }
    }

    suspend fun setCrosshairPositionLocked(locked: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CROSSHAIR_POSITION_LOCKED] = locked
        }
    }

    suspend fun setFpsMonitorEnabled(value: Boolean) {
        context.dataStore.edit { it[Keys.FPS_MONITOR_ENABLED] = value }
    }

    suspend fun setFpsMonitorStyle(style: FpsMonitorStyle) {
        context.dataStore.edit { it[Keys.FPS_MONITOR_STYLE] = style.name }
    }

    suspend fun setFpsMonitorOffset(offsetX: Int, offsetY: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.FPS_MONITOR_OFFSET_X] = offsetX
            prefs[Keys.FPS_MONITOR_OFFSET_Y] = offsetY
        }
    }

    suspend fun getSyncedUserId(): String? {
        val prefs = context.dataStore.data.first()
        return if (prefs[Keys.USER_ID_SYNCED] == true) prefs[Keys.USER_ID] else null
    }

    suspend fun setSyncedUserId(id: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_ID] = id
            prefs[Keys.USER_ID_SYNCED] = true
        }
    }

    suspend fun setLicenseCache(key: String, expiresAtMillis: Long) {
        val now = TrustedClock.now()
        context.dataStore.edit { prefs ->
            val verifiedAt = sealedVerifiedAt(prefs)
            val fresh = verifiedAt != null && now - verifiedAt in 0 until LICENSE_RESEAL_MILLIS
            if (fresh && prefs[Keys.LICENSE_KEY] == key && prefs[Keys.LICENSE_EXPIRES_AT_MILLIS] == expiresAtMillis) return@edit
            prefs[Keys.LICENSE_KEY] = key
            prefs[Keys.LICENSE_EXPIRES_AT_MILLIS] = expiresAtMillis
            val seal = LicenseVault.seal(context, deviceId, key, expiresAtMillis, now)
            if (seal == null) {
                prefs.remove(Keys.LICENSE_VERIFIED_AT_MILLIS)
                prefs.remove(Keys.LICENSE_SEAL)
            } else {
                prefs[Keys.LICENSE_VERIFIED_AT_MILLIS] = now
                prefs[Keys.LICENSE_SEAL] = seal
            }
        }
    }

    /** Waktu verifikasi dari cache, hanya bila segelnya cocok dengan isi cache dan perangkat ini. */
    private fun sealedVerifiedAt(prefs: Preferences): Long? {
        val key = prefs[Keys.LICENSE_KEY] ?: return null
        val expiresAt = prefs[Keys.LICENSE_EXPIRES_AT_MILLIS] ?: return null
        val verifiedAt = prefs[Keys.LICENSE_VERIFIED_AT_MILLIS] ?: return null
        val seal = prefs[Keys.LICENSE_SEAL] ?: return null
        return verifiedAt.takeIf { LicenseVault.matches(context, seal, deviceId, key, expiresAt, it) }
    }

    private val deviceId: String by lazy { DeviceId.read(context) }

    /** Hapus lisensi tersimpan. Dengan [onlyKey], lisensi lain yang baru saja diaktifkan tidak ikut terhapus. */
    suspend fun clearLicenseCache(onlyKey: String? = null) {
        context.dataStore.edit { prefs ->
            if (onlyKey != null && prefs[Keys.LICENSE_KEY] != onlyKey) return@edit
            prefs.remove(Keys.LICENSE_KEY)
            prefs.remove(Keys.LICENSE_EXPIRES_AT_MILLIS)
            prefs.remove(Keys.LICENSE_VERIFIED_AT_MILLIS)
            prefs.remove(Keys.LICENSE_SEAL)
        }
    }

    data class LicenseAttemptState(
        val failedAttemptCount: Int,
        val windowStartMillis: Long?,
        val lockoutUntilMillis: Long?,
    )

    suspend fun getLicenseAttemptState(): LicenseAttemptState {
        val prefs = context.dataStore.data.first()
        return LicenseAttemptState(
            failedAttemptCount = prefs[Keys.LICENSE_FAILED_ATTEMPT_COUNT] ?: 0,
            windowStartMillis = prefs[Keys.LICENSE_ATTEMPT_WINDOW_START_MILLIS],
            lockoutUntilMillis = prefs[Keys.LICENSE_LOCKOUT_UNTIL_MILLIS],
        )
    }

    suspend fun recordFailedLicenseAttempt(
        failedAttemptCount: Int,
        windowStartMillis: Long,
        lockoutUntilMillis: Long?,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LICENSE_FAILED_ATTEMPT_COUNT] = failedAttemptCount
            prefs[Keys.LICENSE_ATTEMPT_WINDOW_START_MILLIS] = windowStartMillis
            if (lockoutUntilMillis != null) {
                prefs[Keys.LICENSE_LOCKOUT_UNTIL_MILLIS] = lockoutUntilMillis
            } else {
                prefs.remove(Keys.LICENSE_LOCKOUT_UNTIL_MILLIS)
            }
        }
    }

    suspend fun clearLicenseAttemptState() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.LICENSE_FAILED_ATTEMPT_COUNT)
            prefs.remove(Keys.LICENSE_ATTEMPT_WINDOW_START_MILLIS)
            prefs.remove(Keys.LICENSE_LOCKOUT_UNTIL_MILLIS)
        }
    }

    suspend fun saveGameProfile(profile: GameProfile) {
        context.dataStore.edit { prefs ->
            val current = GameProfileSerializer.deserialize(prefs[Keys.GAME_PROFILES_JSON]).toMutableMap()
            if (profile.hasAnyTweakEnabled) {
                current[profile.packageName] = profile
            } else {
                current.remove(profile.packageName)
            }
            prefs[Keys.GAME_PROFILES_JSON] = GameProfileSerializer.serialize(current)
        }
    }

    suspend fun deleteGameProfile(packageName: String) {
        context.dataStore.edit { prefs ->
            val current = GameProfileSerializer.deserialize(prefs[Keys.GAME_PROFILES_JSON]).toMutableMap()
            current.remove(packageName)
            prefs[Keys.GAME_PROFILES_JSON] = GameProfileSerializer.serialize(current)
        }
    }

    suspend fun setActiveGameProfilePackage(packageName: String?) {
        context.dataStore.edit { prefs ->
            if (packageName == null) {
                prefs.remove(Keys.ACTIVE_GAME_PROFILE_PACKAGE)
            } else {
                prefs[Keys.ACTIVE_GAME_PROFILE_PACKAGE] = packageName
            }
        }
    }

    suspend fun getActiveGameProfilePackage(): String? {
        val prefs = context.dataStore.data.first()
        return prefs[Keys.ACTIVE_GAME_PROFILE_PACKAGE]
    }

    suspend fun getGameProfiles(): Map<String, GameProfile> {
        val prefs = context.dataStore.data.first()
        return GameProfileSerializer.deserialize(prefs[Keys.GAME_PROFILES_JSON])
    }

    suspend fun recordGameLaunched(packageName: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_PLAYED_GAME_PACKAGE] = packageName
            prefs[Keys.LAST_PLAYED_GAME_AT_MILLIS] = System.currentTimeMillis()
            val previous = prefs[Keys.RECENT_GAME_PACKAGES]
                ?.split(",")
                ?.map { it.trim() }
                .orEmpty()
            prefs[Keys.RECENT_GAME_PACKAGES] = (listOf(packageName) + previous)
                .filter { it.isNotBlank() }
                .distinct()
                .take(8)
                .joinToString(",")
        }
    }

    suspend fun setDashboardCardOrder(order: List<String>) {
        context.dataStore.edit { prefs -> prefs[Keys.DASHBOARD_CARD_ORDER] = order.joinToString(",") }
    }

    /**
     * One-time layout migration for the dashboard redesign. Existing layouts are
     * promoted to Android + Device Hardware first exactly once, and (v3) Recently
     * Played + Game Monitor are moved to the bottom; subsequent user
     * drag-and-drop orders are preserved.
     */
    suspend fun promoteAndroidHardwareCardsOnce() {
        context.dataStore.edit { prefs ->
            val layoutVersion = prefs[Keys.DASHBOARD_CARD_ORDER_LAYOUT_VERSION] ?: 0
            if (layoutVersion < 2) {
                val saved = prefs[Keys.DASHBOARD_CARD_ORDER]
                    ?.split(",")
                    ?.map { it.trim() }
                    ?.filter { it in DEFAULT_DASHBOARD_CARD_ORDER }
                    ?.distinct()
                    .orEmpty()
                var merged = (saved + DEFAULT_DASHBOARD_CARD_ORDER).distinct()
                if (layoutVersion < 1) {
                    merged = listOf("android", "hardware") +
                        merged.filterNot { it == "android" || it == "hardware" }
                }
                // v2: Root Access pairs with RAM on one row instead of sitting alone
                // below the full-width Uptime & Deep Sleep card.
                val ordered = merged.toMutableList()
                ordered.remove("root_access")
                val ramIndex = ordered.indexOf("ram")
                ordered.add(if (ramIndex >= 0) ramIndex else ordered.size, "root_access")
                prefs[Keys.DASHBOARD_CARD_ORDER] = ordered.joinToString(",")
                prefs[Keys.DASHBOARD_CARD_ORDER_LAYOUT_VERSION] = 2
            }
            if (layoutVersion < 3) {
                // v3: Recently Played + Game Monitor dipindah ke paling bawah sekali saja.
                // Setelah ini urutan hasil drag-and-drop user tetap dipertahankan.
                val saved = prefs[Keys.DASHBOARD_CARD_ORDER]
                    ?.split(",")
                    ?.map { it.trim() }
                    ?.filter { it in DEFAULT_DASHBOARD_CARD_ORDER }
                    ?.distinct()
                    .orEmpty()
                val bottom = listOf("recent_games", "game_monitor")
                val ordered = (saved + DEFAULT_DASHBOARD_CARD_ORDER).distinct()
                    .filterNot { it in bottom } + bottom
                prefs[Keys.DASHBOARD_CARD_ORDER] = ordered.joinToString(",")
                prefs[Keys.DASHBOARD_CARD_ORDER_LAYOUT_VERSION] = 3
            }
        }
    }

    suspend fun setLastSeenChangelogVersionCode(versionCode: Int) {
        context.dataStore.edit { prefs -> prefs[Keys.LAST_SEEN_CHANGELOG_VERSION_CODE] = versionCode }
    }

    suspend fun getRewardQuota(featureKey: String, dateKey: String): RewardQuotaState {
        val prefs = context.dataStore.data.first()
        val all = RewardQuotaSerializer.deserialize(prefs[Keys.REWARD_QUOTA_JSON])
        val stored = all[featureKey] ?: return RewardQuotaState.empty(featureKey, dateKey)
        return if (stored.dateKey == dateKey) stored else RewardQuotaState.empty(featureKey, dateKey)
    }

    suspend fun setRewardQuota(state: RewardQuotaState) {
        context.dataStore.edit { prefs ->
            val current = RewardQuotaSerializer.deserialize(prefs[Keys.REWARD_QUOTA_JSON]).toMutableMap()
            current[state.featureKey] = state
            prefs[Keys.REWARD_QUOTA_JSON] = RewardQuotaSerializer.serialize(current)
        }
    }

    suspend fun setDailyBonusClaimed(dateKey: String, streak: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DAILY_BONUS_LAST_DATE] = dateKey
            prefs[Keys.DAILY_BONUS_STREAK] = streak
        }
    }
}
