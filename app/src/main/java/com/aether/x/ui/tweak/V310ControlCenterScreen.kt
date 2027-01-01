package com.aether.x.ui.tweak

import com.aether.x.ui.icons.RemixIcons
import android.os.Build
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.ui.components.LiquidOutlinedButton
import com.aether.x.ui.components.LiquidButton
import com.aether.x.BuildConfig
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.data.AetherXPreferences
import com.aether.x.data.GameProfileSerializer
import com.aether.x.data.TweakHistoryRepository
import com.aether.x.data.TweakHistoryEntry
import com.aether.x.ui.components.ExpandReveal
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.InfoItem
import com.aether.x.ui.components.NoteText
import com.aether.x.ui.theme.LocalAetherPalette
import androidx.compose.material3.Icon
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.aether.x.core.locale.str
import com.aether.x.R

/**
 * v3.10 utility center kept intentionally focused: device compatibility,
 * local tweak history, and game-profile backup/restore.
 */
@Composable
fun V310ControlCenterScreen(
    modifier: Modifier = Modifier,
    onOpenMonitor: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context.applicationContext) { AetherXPreferences(context.applicationContext) }
    val privilege by PrivilegeManager.status.collectAsStateWithLifecycle()
    val historyRepository = remember(context.applicationContext) { TweakHistoryRepository(context.applicationContext) }
    var history by remember { mutableStateOf(historyRepository.read()) }
    var importExportMessage by remember { mutableStateOf<String?>(null) }

    fun refreshHistory() { history = historyRepository.read() }

    val exportProfiles = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val profiles = preferences.preferences.first()
                val raw = GameProfileSerializer.serialize(profiles.gameProfiles)
                val written = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(raw) }
                            ?: error(str(R.string.v310_error_open_target))
                    }.isSuccess
                }
                importExportMessage = if (written) str(R.string.v310_control_center_profil_berhasil_diekspor, profiles.gameProfiles.size) else str(R.string.v310_control_center_ekspor_gagal_coba_pilih_lokasi)
                historyRepository.record(str(R.string.v310_control_center_ekspor_profil), str(R.string.v310_control_center_profil, profiles.gameProfiles.size), written)
                refreshHistory()
            }
        }
    }

    val importProfiles = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: error(str(R.string.v310_error_file_unreadable))
                        val json = JSONObject(raw)
                        val parsed = GameProfileSerializer.deserialize(json.toString())
                        if (parsed.isEmpty() && json.length() > 0) error(str(R.string.v310_error_profile_format))
                        parsed.mapNotNull { (pkg, profile) ->
                            val normalizedPkg = pkg.trim()
                            if (!normalizedPkg.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))) null
                            else normalizedPkg to profile.copy(packageName = normalizedPkg)
                        }
                    }
                }
                try {
                    val profiles = result.getOrThrow()
                    withContext(Dispatchers.IO) {
                        profiles.forEach { (_, profile) -> preferences.saveGameProfile(profile) }
                    }
                    importExportMessage = str(R.string.v310_control_center_impor_selesai_profil_diproses, profiles.size)
                    historyRepository.record(str(R.string.v310_control_center_impor_profil), str(R.string.v310_control_center_profil, profiles.size), true)
                } catch (error: Throwable) {
                    importExportMessage = str(R.string.v310_control_center_impor_gagal, error.message ?: str(R.string.v310_control_center_format_file_tidak_valid))
                    historyRepository.record(str(R.string.v310_control_center_impor_profil), error.message ?: str(R.string.v310_control_center_format_file_tidak_valid_2), false)
                }
                refreshHistory()
            }
        }
    }

    val socManufacturer = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() } ?: Build.MANUFACTURER
        } else Build.MANUFACTURER
    }
    val socModel = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() } ?: Build.HARDWARE
        } else Build.HARDWARE
    }
    val cpuReadable = remember { File("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor").exists() }
    val gpuNodes = remember {
        runCatching {
            File("/sys/class/devfreq").listFiles().orEmpty()
                .map { it.name }
                .filter { name -> name.contains("gpu", true) || name.contains("mali", true) || name.contains("kgsl", true) }
        }.getOrDefault(emptyList())
    }

    LaunchedEffect(Unit) { refreshHistory() }

    val palette = LocalAetherPalette.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Group(
            title = str(R.string.v310_control_center_kompatibilitas_perangkat),
            trailing = "v${BuildConfig.VERSION_NAME}",
            enterIndex = 0,
        ) {
            InfoItem(str(R.string.v310_control_center_perangkat), "${Build.MANUFACTURER} ${Build.MODEL}", RemixIcons.Devices)
            InfoItem("SoC", "$socManufacturer · $socModel", RemixIcons.Memory)
            InfoItem("Android", str(R.string.v310_control_center_api, Build.VERSION.RELEASE, Build.VERSION.SDK_INT), RemixIcons.Info)
            InfoItem("ABI", Build.SUPPORTED_ABIS.joinToString(", "), RemixIcons.Code)
            StatusItem(
                "Root",
                str(
                    when {
                        privilege.rootGranted -> R.string.v310_control_center_diizinkan
                        privilege.rootAvailable == true -> R.string.v310_control_center_terdeteksi_belum_diizinkan
                        else -> R.string.advanced_hardware_metrics_card_tidak_tersedia
                    },
                ),
                privilege.rootGranted,
            )
            StatusItem(
                str(R.string.v310_control_center_cpu_interface),
                str(if (cpuReadable) R.string.v310_control_center_terdeteksi else R.string.v310_control_center_belum_terbaca),
                cpuReadable,
            )
            StatusItem(
                str(R.string.v310_control_center_gpu_node),
                gpuNodes.firstOrNull() ?: str(R.string.v310_control_center_tidak_terdeteksi_akses_dibatasi),
                gpuNodes.isNotEmpty(),
            )
            GroupItem {
                Text(
                    str(R.string.v310_control_center_status_interface_dibaca_dari_file),
                    color = palette.textSecondary, style = MaterialTheme.typography.bodySmall,
                )
                LiquidButton(onClick = onOpenMonitor, modifier = Modifier.fillMaxWidth(), enabled = privilege.rootGranted) {
                    Icon(RemixIcons.MonitorHeart, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                    Text(
                        str(
                            if (privilege.rootGranted) R.string.v310_control_center_buka_monitor_hardware_lanjutan
                            else R.string.v310_control_center_monitor_memerlukan_izin_root,
                        ),
                    )
                }
            }
        }

        Group(title = str(R.string.v310_control_center_cadangan_profil_game), enterIndex = 1) {
            GroupItem {
                Text(
                    str(R.string.v310_control_center_cadangkan_atau_pindahkan_profil_game),
                    color = palette.textSecondary, style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidOutlinedButton(
                        onClick = { exportProfiles.launch("AetherX_game_profiles.json") },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(RemixIcons.FileUpload, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        Text(str(R.string.v310_control_center_ekspor))
                    }
                    LiquidButton(
                        onClick = { importProfiles.launch(arrayOf("application/json", "text/plain")) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(RemixIcons.FileDownload, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        Text(str(R.string.v310_control_center_impor))
                    }
                }
                ExpandReveal(importExportMessage != null) {
                    Text(
                        importExportMessage.orEmpty(),
                        color = palette.textPrimary, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Group(
            title = str(R.string.v310_control_center_riwayat_tweak),
            trailing = history.size.takeIf { it > 0 }?.toString(),
            enterIndex = 2,
        ) {
            if (history.isEmpty()) {
                GroupItem {
                    Text(
                        str(R.string.v310_control_center_belum_ada_riwayat_perubahan),
                        color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            history.take(8).forEach { HistoryRow(it) }
            ExpandReveal(history.isNotEmpty()) {
                GroupItem(onClick = { historyRepository.clear(); refreshHistory() }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(RemixIcons.DeleteSweep, contentDescription = null, tint = palette.danger, modifier = Modifier.size(20.dp))
                        Text(
                            str(R.string.v310_control_center_hapus_riwayat),
                            color = palette.danger, style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
        NoteText(str(R.string.v310_control_center_riwayat_lokal_menyimpan_perubahan_yang))
    }
}

@Composable
private fun StatusItem(label: String, value: String, ok: Boolean) {
    val palette = LocalAetherPalette.current
    InfoItem(
        label, value,
        if (ok) RemixIcons.CheckCircle else RemixIcons.WarningAmber,
        if (ok) palette.success else palette.warning,
    )
}

@Composable
private fun HistoryRow(item: TweakHistoryEntry) {
    val palette = LocalAetherPalette.current
    GroupItem {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                if (item.success) RemixIcons.CheckCircle else RemixIcons.WarningAmber,
                contentDescription = null,
                tint = if (item.success) palette.success else palette.danger,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.title, color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                if (item.detail.isNotBlank()) {
                    Text(item.detail, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(item.timestamp)),
                color = palette.textMuted, style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
