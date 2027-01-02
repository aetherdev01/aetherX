package com.aether.x.ui.monitor

import com.aether.x.ui.components.pressBounce
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.R
import com.aether.x.core.apps.GameProfileCatalog
import com.aether.x.core.locale.str
import com.aether.x.core.monitor.GameSession
import com.aether.x.core.monitor.GameSessionRepository
import com.aether.x.ui.components.EmptyState
import com.aether.x.ui.components.ExpandReveal
import com.aether.x.ui.components.GaugeRing
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.IconBadge
import com.aether.x.ui.components.PopupDialog
import com.aether.x.ui.components.RollingText
import com.aether.x.ui.components.StatRow
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.pulseAlphaState
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GameMonitorScreen(
    rootGranted: Boolean,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    LaunchedEffect(context.applicationContext) {
        GameSessionRepository.initialize(context.applicationContext)
    }
    val sessions by GameSessionRepository.sessions.collectAsStateWithLifecycle()
    var expandedGame by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedSession by rememberSaveable { mutableStateOf<String?>(null) }
    var sessionToDelete by remember { mutableStateOf<GameSession?>(null) }
    var sessionToShare by remember { mutableStateOf<GameSession?>(null) }
    val active = sessions.firstOrNull { it.endedAtMs == null }
    val grouped = sessions.groupBy { it.packageName }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        StatusHeader(rootGranted, active != null)
        if (active != null) ActiveSession(active)

        if (grouped.isEmpty()) {
            EmptyState(
                RemixIcons.SportsEsports,
                str(if (rootGranted) R.string.game_monitor_history_empty_root else R.string.game_monitor_riwayat_masih_kosong_setelah_akses),
            )
        } else {
            Group(title = str(R.string.game_monitor_riwayat_game), trailing = grouped.size.toString(), enterIndex = 2) {
                grouped.forEach { (packageName, gameSessions) ->
                    val open = expandedGame == packageName
                    GameRow(packageName, gameSessions, open) {
                        expandedGame = if (open) null else packageName
                        expandedSession = null
                    }
                    ExpandReveal(open) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            gameSessions.forEach { session ->
                                SessionRow(
                                    session = session,
                                    expanded = expandedSession == session.id,
                                    onToggle = { expandedSession = if (expandedSession == session.id) null else session.id },
                                    onDelete = { sessionToDelete = session },
                                    onShare = { sessionToShare = session },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    sessionToShare?.let { session -> SessionCardDialog(session) { sessionToShare = null } }

    sessionToDelete?.let { session ->
        PopupDialog(
            onDismissRequest = { sessionToDelete = null },
            icon = RemixIcons.Delete,
            iconTint = MaterialTheme.colorScheme.error,
            title = str(R.string.game_monitor_hapus_rekaman_2),
            message = str(R.string.game_monitor_rekaman_pada_akan_dihapus_permanen, session.gameName, formatDate(session.startedAtMs)),
            confirmLabel = str(R.string.game_monitor_hapus),
            onConfirm = {
                GameSessionRepository.deleteSession(session.id)
                if (expandedSession == session.id) expandedSession = null
                sessionToDelete = null
            },
            confirmIsDestructive = true,
            dismissLabel = str(R.string.membership_logout_cancel),
        )
    }
}

@Composable
private fun StatusHeader(rootGranted: Boolean, recording: Boolean) {
    val palette = LocalAetherPalette.current
    val color = when {
        !rootGranted -> palette.danger
        recording -> palette.accent
        else -> palette.textMuted
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).cardEnterAnimation(0),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Titik berdenyut selama merekam.
        val pulse = if (recording) pulseAlphaState() else null
        Box(Modifier.padding(top = 6.dp).size(12.dp).graphicsLayer { alpha = pulse?.value ?: 1f }.clip(CircleShape).background(color))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RollingText(
                str(
                    when {
                        !rootGranted -> R.string.game_monitor_root_dibutuhkan
                        recording -> R.string.game_monitor_sedang_merekam_sesi_game
                        else -> R.string.game_monitor_menunggu_game_dibuka
                    },
                ),
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                palette.textPrimary,
            )
            Text(
                str(
                    if (rootGranted) R.string.game_monitor_game_yang_dikenali_dari_katalog
                    else R.string.game_monitor_berikan_akses_root_melalui_magisk,
                ),
                style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
            )
        }
    }
}

@Composable
private fun ActiveSession(session: GameSession) {
    val palette = LocalAetherPalette.current
    val points = remember(session.samples) { session.samples.mapNotNull { it.fps?.toFloat() } }
    val lowFps = session.currentFps?.let { it < 30 } == true
    val ceiling = maxOf(60f, points.maxOrNull() ?: 60f)
    Group(title = session.gameName, trailing = formatDuration(session.durationMs), enterIndex = 1) {
        GroupItem {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                GaugeRing(
                    (session.currentFps ?: 0) / ceiling, size = 104.dp, stroke = 10.dp,
                    color = if (lowFps) palette.danger else palette.accent,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RollingText(
                            valueOrDash(session.currentFps, ""),
                            MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            palette.textPrimary,
                        )
                        Text("FPS", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GameAppIcon(session.packageName, session.gameName, 40.dp)
                    StatRow(
                        str(R.string.game_monitor_terendah) to valueOrDash(session.minFps, ""),
                        str(R.string.game_monitor_tertinggi) to valueOrDash(session.maxFps, ""),
                    )
                }
            }
            ExpandReveal(lowFps) {
                Text(
                    str(R.string.game_monitor_fps_terlalu_rendah_peringatan_telah),
                    style = MaterialTheme.typography.labelMedium, color = palette.danger,
                )
            }
        }
        GroupItem {
            FpsChart(
                points, ceiling,
                R.string.game_monitor_mengumpulkan_data_fps_jika_belum, R.string.game_monitor_first_sample_help,
            )
        }
        GroupItem { SessionStats(session) }
    }
}

@Composable
private fun FpsChart(points: List<Float>, ceiling: Float, emptyText: Int, singleText: Int) {
    if (points.size >= 2) {
        RealtimeLineChart(points, ceiling, LocalAetherPalette.current.accent)
    } else {
        Text(
            str(if (points.isEmpty()) emptyText else singleText),
            style = MaterialTheme.typography.bodySmall, color = LocalAetherPalette.current.textSecondary,
        )
    }
}

@Composable
private fun GameRow(packageName: String, sessions: List<GameSession>, open: Boolean, onClick: () -> Unit) {
    val palette = LocalAetherPalette.current
    val latest = sessions.first()
    GroupItem(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GameAppIcon(packageName, latest.gameName, 46.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    latest.gameName, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    str(R.string.game_monitor_sesi_terakhir, sessions.size, formatDate(latest.startedAtMs)),
                    style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
                )
            }
            FpsValue(latest.averageFps)
            Chevron(open)
        }
    }
}

@Composable
private fun SessionRow(
    session: GameSession,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
) {
    val palette = LocalAetherPalette.current
    GroupItem(onClick = onToggle) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(formatDate(session.startedAtMs), style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                Text(
                    formatDuration(session.durationMs) + " · " +
                        str(if (session.endedAtMs == null) R.string.game_monitor_session_running else R.string.game_monitor_session_completed),
                    style = MaterialTheme.typography.bodySmall, color = palette.textSecondary,
                )
            }
            FpsValue(session.averageFps)
            Chevron(expanded)
        }
        ExpandReveal(expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val points = remember(session.samples) { session.samples.mapNotNull { it.fps?.toFloat() } }
                FpsChart(
                    points, maxOf(60f, points.maxOrNull() ?: 60f),
                    R.string.game_monitor_tidak_ada_sampel_fps_valid, R.string.game_monitor_sampel_tambahan_diperlukan_untuk_membent,
                )
                SessionStats(session)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        str(R.string.game_monitor_paket, session.packageName),
                        style = MaterialTheme.typography.labelSmall, color = palette.textMuted, modifier = Modifier.weight(1f),
                    )
                    if (session.endedAtMs != null) {
                        if (session.averageFps != null) {
                            IconButton(onClick = onShare, modifier = Modifier.pressBounce()) {
                                Icon(RemixIcons.Share, str(R.string.session_card_share_cd, session.gameName), tint = palette.accent)
                            }
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.pressBounce()) {
                            Icon(RemixIcons.Delete, str(R.string.game_monitor_hapus_rekaman, session.gameName), tint = palette.danger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FpsValue(average: Int?) {
    val palette = LocalAetherPalette.current
    Column(horizontalAlignment = Alignment.End) {
        Text(
            valueOrDash(average, ""), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = if (average != null && average < 30) palette.danger else palette.textPrimary,
        )
        Text("FPS", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
    }
}

@Composable
private fun Chevron(open: Boolean) {
    val rotation by animateFloatAsState(if (open) 180f else 0f, label = "monitorChevron")
    Icon(
        RemixIcons.ExpandMore, contentDescription = null, tint = LocalAetherPalette.current.textMuted,
        modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rotation },
    )
}

@Composable
private fun GameAppIcon(packageName: String, gameName: String, size: Dp) {
    val context = LocalContext.current
    // Dimuat di luar main thread: membuka sesi tidak menahan animasinya.
    val loaded = produceState<ImageBitmap?>(null, packageName) {
        value = GameProfileCatalog.loadIconForPackage(context, packageName)
    }
    val icon = loaded.value
    if (icon != null) {
        Image(icon, str(R.string.game_monitor_ikon, gameName), Modifier.size(size).clip(RoundedCornerShape(13.dp)))
    } else {
        IconBadge(RemixIcons.SportsEsports, size = size)
    }
}

@Composable
private fun SessionStats(session: GameSession) {
    val now = str(if (session.endedAtMs == null) R.string.game_monitor_sekarang else R.string.game_monitor_akhir)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StatRow(
            "FPS $now" to valueOrDash(session.currentFps, ""),
            str(R.string.game_monitor_fps_rata_rata) to valueOrDash(session.averageFps, ""),
            str(R.string.game_monitor_fps_terendah) to valueOrDash(session.minFps, ""),
            str(R.string.game_monitor_fps_tertinggi) to valueOrDash(session.maxFps, ""),
        )
        StatRow(
            str(R.string.game_monitor_cpu_rata_rata) to valueOrDash(session.averageCpuPercent, "%"),
            str(R.string.game_monitor_cpu_maksimum) to valueOrDash(session.maxCpuPercent, "%"),
            str(R.string.game_monitor_gpu_rata_rata) to valueOrDash(session.averageGpuPercent, "%"),
            str(R.string.game_monitor_gpu_maksimum) to valueOrDash(session.maxGpuPercent, "%"),
        )
        val drops = str(R.string.game_monitor_drop_di_bawah_30_fps) to str(R.string.game_monitor_kali, session.lowFpsCount)
        if (session.temperatureStartC != null || session.currentTemperatureC != null || session.maxTemperatureC != null) {
            StatRow(
                str(R.string.game_monitor_suhu, now) to valueOrDash(session.currentTemperatureC?.roundToInt(), "°C"),
                str(R.string.game_monitor_suhu_maksimum) to valueOrDash(session.maxTemperatureC?.roundToInt(), "°C"),
                str(R.string.game_monitor_kenaikan_suhu) to valueOrDash(session.temperatureRiseC?.roundToInt(), "°C"),
                drops,
            )
        } else {
            StatRow(
                drops,
                "GPU clock" to valueOrDash(session.currentGpuFreqMhz?.roundToInt(), str(R.string.game_monitor_mhz)),
            )
        }
    }
}

private fun valueOrDash(value: Int?, suffix: String): String = value?.let { "$it$suffix" } ?: "—"
internal fun formatDate(time: Long): String = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(time))

internal fun formatDuration(millis: Long): String {
    val total = (millis.coerceAtLeast(0L) / 1000L).toInt()
    return when {
        total >= 3600 -> str(R.string.game_monitor_durasi_jam, total / 3600, total % 3600 / 60)
        total >= 60 -> str(R.string.game_monitor_durasi_menit, total / 60, total % 60)
        else -> str(R.string.game_monitor_durasi_detik, total)
    }
}
