package com.aether.x.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aether.x.BuildConfig
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.data.AetherXPreferences
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.InfoItem
import com.aether.x.ui.components.LiquidButton
import com.aether.x.ui.components.PageEdge
import com.aether.x.ui.components.PageHeader
import com.aether.x.ui.components.SwitchItem
import com.aether.x.ui.components.withoutBottom
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.update.UpdateViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onManageAccess: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(),
    /** Baris tautan (Keanggotaan, Tentang, Panduan) untuk grup teratas. */
    links: @Composable ColumnScope.() -> Unit = {},
) {
    val prefs by viewModel.state.collectAsStateWithLifecycle()
    var overlayGranted by remember { mutableStateOf(viewModel.canDrawOverlays()) }

    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val preferences = remember(context.applicationContext) { AetherXPreferences(context.applicationContext) }
    val updateViewModel: UpdateViewModel = viewModel()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = viewModel.canDrawOverlays()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding.withoutBottom())
            .verticalScroll(rememberScrollState())
            .padding(
                start = PageEdge,
                end = PageEdge,
                top = 16.dp,
                bottom = 16.dp + contentPadding.calculateBottomPadding(),
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(
            title = stringResource(R.string.nav_settings),
            subtitle = str(R.string.settings_atur_tampilan_kontrol_game_interaksi),
        )

        Group(enterIndex = 0, content = links)

        LanguageSettingsSection(enterIndex = 1)

        AppearanceSettingsSection(
            darkModePref = prefs.darkModePref,
            blurStrength = prefs.blurStrength,
            liquidGlassLevel = prefs.liquidGlassLevel,
            onDarkModeChange = viewModel::setDarkModePref,
            onBlurChange = viewModel::setBlurStrength,
            onLiquidGlassLevelChange = viewModel::setLiquidGlassLevel,
            enterIndex = 2,
        )

        CrosshairSettingsSection(
            enabled = prefs.crosshairEnabled,
            style = prefs.crosshairStyle,
            colorArgb = prefs.crosshairColor,
            sizeDp = prefs.crosshairSize,
            rotationDegrees = prefs.crosshairRotationDegrees,
            offsetX = prefs.crosshairOffsetX,
            offsetY = prefs.crosshairOffsetY,
            overlayPermissionGranted = overlayGranted,

            onEnabledChange = { enabled -> viewModel.setCrosshairEnabled(enabled, activity) },
            onRequestOverlayPermission = viewModel::openOverlayPermissionSettings,
            onStyleChange = viewModel::setCrosshairStyle,
            onColorChange = viewModel::setCrosshairColor,
            onSizeChange = viewModel::setCrosshairSize,
            onRotationChange = viewModel::setCrosshairRotation,
            onNudgePosition = viewModel::nudgeCrosshairPosition,
        )

        Group(title = str(R.string.settings_group_interaction), enterIndex = 4) {
            SwitchItem(
                label = stringResource(R.string.setup_low_end_title),
                description = stringResource(R.string.setup_low_end_desc),
                checked = prefs.lowEndMode,
                onCheckedChange = { enabled -> scope.launch { preferences.setLowEndMode(enabled) } },
                icon = RemixIcons.Speed,
            )
            SwitchItem(
                label = str(R.string.settings_getaran_sentuhan),
                description = str(R.string.settings_respons_haptik_pada_kontrol_yang),
                checked = prefs.hapticsEnabled,
                onCheckedChange = { enabled -> scope.launch { preferences.setHapticsEnabled(enabled) } },
                icon = RemixIcons.Vibration,
            )
            SwitchItem(
                label = str(R.string.settings_kurangi_animasi),
                description = str(R.string.settings_kurangi_pergerakan_transisi_dan_animasi),
                checked = prefs.reduceMotionEnabled,
                onCheckedChange = { enabled -> scope.launch { preferences.setReduceMotionEnabled(enabled) } },
                icon = RemixIcons.Layers,
            )
        }

        val update = updateState.info
        val updateAvailable = update.latestVersionCode > updateState.currentVersionCode
        Group(title = str(R.string.settings_pusat_pembaruan), enterIndex = 5) {
            InfoItem(str(R.string.settings_versi_terpasang), BuildConfig.VERSION_NAME, RemixIcons.Info)
            if (updateAvailable) {
                InfoItem(
                    str(R.string.settings_versi_tersedia),
                    update.latestVersionName.ifBlank { str(R.string.settings_build, update.latestVersionCode) },
                    RemixIcons.Download,
                )
            }
            GroupItem {
                if (updateAvailable) {
                    LiquidButton(
                        onClick = {
                            runCatching {
                                val uri = Uri.parse(update.downloadUrl)
                                require(uri.scheme == "https")
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }
                        },
                        enabled = update.downloadUrl.startsWith("https://"),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(str(R.string.settings_buka_unduhan_update)) }
                } else {
                    Text(
                        str(
                            if (update.latestVersionCode <= 0) R.string.settings_informasi_update_belum_tersedia_periksa
                            else R.string.settings_aplikasi_sudah_memakai_versi_terbaru,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
