package com.aether.x.ui.tweak

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.aether.x.core.locale.AppLanguage
import com.aether.x.core.locale.LocaleManager
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.ui.components.IconBadge
import com.aether.x.ui.components.LiquidPillOption
import com.aether.x.ui.components.LiquidPillTabs
import com.aether.x.ui.components.PageHeader
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class HubGame(val pkg: String, val label: String, val icon: ImageBitmap?)

private fun loadGames(context: Context): List<HubGame> {
    val pm = context.packageManager
    @Suppress("DEPRECATION")
    return pm.getInstalledApplications(0)
        .filter { it.category == ApplicationInfo.CATEGORY_GAME || it.flags and ApplicationInfo.FLAG_IS_GAME != 0 }
        .map { info ->
            val icon = runCatching { pm.getApplicationIcon(info).toBitmap(width = 128, height = 128).asImageBitmap() }.getOrNull()
            HubGame(info.packageName, pm.getApplicationLabel(info).toString(), icon)
        }
        .sortedBy { it.label.lowercase() }
}

/** Pusat game: hanya perintah resmi Android, jadi tidak tergantung chipset. */
@Composable
fun GameHubScreen(contentPadding: PaddingValues, onOpenProfiles: () -> Unit) {
    val context = LocalContext.current
    val en = remember(context) { LocaleManager.current(context) == AppLanguage.ENGLISH }
    fun t(id: String, english: String) = if (en) english else id
    val status by PrivilegeManager.status.collectAsState()
    val scope = rememberCoroutineScope()
    var games by remember { mutableStateOf<List<HubGame>?>(null) }
    var selected by remember { mutableStateOf<HubGame?>(null) }
    var scale by remember { mutableStateOf("1.0") }
    var fps by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var succeeded by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        games = withContext(Dispatchers.IO) { loadGames(context) }
        selected = games?.firstOrNull()
    }

    fun run(name: String, vararg commands: String) {
        scope.launch {
            busy = true
            result = "$name…"
            succeeded = null
            val output = withContext(Dispatchers.IO) { Shell.cmd(commands.joinToString(" && ")).exec() }
            result = if (output.isSuccess) {
                "$name: " + t("berhasil", "done")
            } else {
                "$name: " + t("gagal atau tidak didukung perangkat ini. ", "failed or unsupported. ") + output.out.lastOrNull().orEmpty()
            }
            succeeded = output.isSuccess
            busy = false
        }
    }

    val pkg = selected?.pkg
    val ready = status.rootGranted && pkg != null && !busy
    val android13 = Build.VERSION.SDK_INT >= 33

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 32.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeader("Game") }
        item {
            HubHero(
                game = selected,
                loading = games == null,
                emptyText = t("Belum ada game terdeteksi", "No games detected"),
                playText = t("Mainkan", "Play"),
                onPlay = { pkg?.let { context.packageManager.getLaunchIntentForPackage(it) }?.let(context::startActivity) },
            )
        }
        val list = games.orEmpty()
        if (list.size > 1) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
                items(list, key = { it.pkg }) { game ->
                    HubGameIcon(game, selected = game.pkg == pkg) { selected = game; result = "" }
                }
            }
        }
        if (!status.rootGranted) item {
            HubCard(RemixIcons.Lock, t("Akses root diperlukan", "Root access required"), t("Semua pengaturan di bawah ini berjalan lewat root.", "Everything below runs through root."), index = 1) {
                Button(onClick = { PrivilegeManager.requestRoot() }) { Text(t("Minta akses", "Request access")) }
            }
        }
        item {
            AnimatedVisibility(
                visible = result.isNotEmpty(),
                enter = expandVertically(spring(0.8f, Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                val colors = MaterialTheme.colorScheme
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(if (succeeded == false) colors.errorContainer else colors.primaryContainer)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (succeeded) {
                        null -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        true -> Icon(RemixIcons.CheckCircle, null, tint = colors.primary)
                        false -> Icon(RemixIcons.WarningAmber, null, tint = colors.onErrorContainer)
                    }
                    Text(result, style = MaterialTheme.typography.bodyMedium, color = if (succeeded == false) colors.onErrorContainer else colors.onSurface)
                }
            }
        }
        item {
            HubCard(
                RemixIcons.Monitor,
                t("Resolusi dan batas FPS", "Resolution and FPS cap"),
                if (android13) t("Game ditutup saat diterapkan. Sebagian game menolaknya.", "The game closes when applied. Some games opt out.")
                else t("Butuh Android 13 atau lebih baru.", "Requires Android 13 or newer."),
                index = 2,
            ) {
                val scales = listOf("1.0", "0.9", "0.8", "0.7")
                val rates = listOf(0, 30, 40, 60, 90)
                LiquidPillTabs(
                    options = listOf("100%", "90%", "80%", "70%").map { LiquidPillOption(it) },
                    selectedIndex = scales.indexOf(scale),
                    onSelect = { scale = scales[it] },
                )
                LiquidPillTabs(
                    options = rates.map { LiquidPillOption(if (it == 0) "Auto" else "$it") },
                    selectedIndex = rates.indexOf(fps),
                    onSelect = { fps = rates[it] },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = ready && android13, onClick = {
                        val config = "mode=2,downscaleFactor=$scale" + if (fps > 0) ",fps=$fps" else ""
                        run(
                            t("Resolusi dan FPS", "Resolution and FPS"),
                            "device_config put game_overlay $pkg $config",
                            // Baca ulang: nilai yang ditolak sistem tidak boleh dilaporkan berhasil.
                            "[ \"\$(device_config get game_overlay $pkg)\" = \"$config\" ]",
                            "cmd game mode performance $pkg",
                            "am force-stop $pkg",
                        )
                    }) { Text(t("Terapkan", "Apply")) }
                    TextButton(enabled = ready && android13, onClick = {
                        run("Reset", "device_config delete game_overlay $pkg", "cmd game mode standard $pkg", "am force-stop $pkg")
                    }) { Text("Reset") }
                }
            }
        }
        item {
            HubCard(RemixIcons.RocketLaunch, t("Optimalkan kode game", "Optimize game code"), t("Kompilasi penuh agar buka dan main lebih lancar. Bisa beberapa menit.", "Full compile for smoother loading. May take minutes."), index = 3) {
                FilledTonalButton(enabled = ready, onClick = { run(t("Kompilasi", "Compile"), "cmd package compile -m speed -f $pkg") }) { Text(t("Jalankan", "Run")) }
            }
        }
        item {
            HubCard(RemixIcons.CleaningServices, t("Bersihkan latar belakang", "Clear background apps"), t("Menutup proses latar yang aman ditutup.", "Kills background processes that are safe to kill."), index = 4) {
                FilledTonalButton(enabled = status.rootGranted && !busy, onClick = { run("RAM", "am kill-all") }) { Text(t("Bersihkan", "Clear")) }
            }
        }
        item {
            HubCard(RemixIcons.NotificationsOff, t("Jangan ganggu", "Do not disturb"), t("Saring notifikasi selama bermain.", "Filter notifications while playing."), index = 5) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(enabled = status.rootGranted && !busy, onClick = { run("DND", "cmd notification set_dnd priority") }) { Text(t("Aktifkan", "On")) }
                    TextButton(enabled = status.rootGranted && !busy, onClick = { run("DND", "cmd notification set_dnd off") }) { Text(t("Matikan", "Off")) }
                }
            }
        }
        item {
            val source = rememberPressScaleInteractionSource()
            Row(
                Modifier.fillMaxWidth().pressScale(source, 0.97f).aetherCardSurface(RoundedCornerShape(28.dp))
                    .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onOpenProfiles)
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconBadge(RemixIcons.Tune, size = 46.dp, shape = RoundedCornerShape(16.dp))
                Text(t("Profil per game", "Per-game profiles"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(RemixIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Kartu utama: game terpilih berganti dengan animasi, tombol main selalu di tempat yang sama. */
@Composable
private fun HubHero(game: HubGame?, loading: Boolean, emptyText: String, playText: String, onPlay: () -> Unit) {
    val palette = LocalAetherPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cardEnterAnimation(0)
            .clip(RoundedCornerShape(34.dp))
            .background(Brush.linearGradient(listOf(palette.accentContainer, palette.surface)))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        AnimatedContent(
            targetState = game,
            transitionSpec = {
                (fadeIn(tween(240)) + scaleIn(spring(0.7f, Spring.StiffnessMediumLow), initialScale = 0.85f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.92f))
            },
            label = "hubHero",
        ) { current ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                HubIcon(current, 76.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (current == null && loading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
                    } else {
                        Text(current?.label ?: emptyText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        current?.let { Text(it.pkg, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        Button(onClick = onPlay, enabled = game != null, modifier = Modifier.fillMaxWidth().height(54.dp)) {
            Icon(RemixIcons.PlayArrow, null)
            Text(playText, Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HubIcon(game: HubGame?, size: Dp) {
    val shape = RoundedCornerShape(size * 0.3f)
    if (game?.icon != null) Image(game.icon, null, Modifier.size(size).clip(shape))
    else IconBadge(RemixIcons.SportsEsports, size = size, shape = shape)
}

@Composable
private fun HubGameIcon(game: HubGame, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val source = rememberPressScaleInteractionSource()
    val ring by animateColorAsState(if (selected) colors.primary else Color.Transparent, label = "hubRing")
    Box(
        Modifier
            .pressScale(source, 0.9f)
            .clip(RoundedCornerShape(22.dp))
            .border(2.5.dp, ring, RoundedCornerShape(22.dp))
            .clickable(interactionSource = source, indication = LocalIndication.current, onClickLabel = game.label, role = Role.Button, onClick = onClick)
            .padding(6.dp),
    ) { HubIcon(game, 52.dp) }
}

@Composable
private fun HubCard(icon: ImageVector, title: String, description: String, index: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().cardEnterAnimation(index).aetherCardSurface(RoundedCornerShape(28.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(icon, size = 46.dp, shape = RoundedCornerShape(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        content()
    }
}
