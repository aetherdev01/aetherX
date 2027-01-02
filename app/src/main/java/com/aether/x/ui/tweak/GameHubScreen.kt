package com.aether.x.ui.tweak

import com.aether.x.ui.components.heroSurface
import com.aether.x.ui.components.SectionHeading
import com.aether.x.ui.components.ActionTile
import com.aether.x.ui.components.pressBounce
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aether.x.core.apps.GameProfileCatalog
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

/** Pusat game: hanya perintah resmi Android, jadi tidak tergantung chipset. */
@Composable
fun GameHubScreen(contentPadding: PaddingValues, onOpenProfiles: () -> Unit) {
    val context = LocalContext.current
    val en = remember(context) { LocaleManager.current(context) == AppLanguage.ENGLISH }
    fun t(id: String, english: String) = if (en) english else id
    val status by PrivilegeManager.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var games by remember { mutableStateOf<List<HubGame>?>(null) }
    var selected by remember { mutableStateOf<HubGame?>(null) }
    var scale by remember { mutableStateOf("1.0") }
    var fps by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var succeeded by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        GameProfileCatalog.installedGames(context.applicationContext).collect { installed ->
            val list = installed.map { HubGame(it.packageName, it.label, it.icon) }
            games = list
            selected = list.firstOrNull { it.pkg == selected?.pkg } ?: list.firstOrNull()
        }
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
                games = games.orEmpty(),
                onSelect = { selected = it; result = "" },
                onPlay = { pkg?.let { context.packageManager.getLaunchIntentForPackage(it) }?.let(context::startActivity) },
            )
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
                    TextButton(modifier = Modifier.pressBounce(), enabled = ready && android13, onClick = {
                        run("Reset", "device_config delete game_overlay $pkg", "cmd game mode standard $pkg", "am force-stop $pkg")
                    }) { Text("Reset") }
                }
            }
        }
        item { SectionHeading(t("Alat cepat", "Quick tools")) }
        item {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max).cardEnterAnimation(3),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ActionTile(
                    icon = RemixIcons.RocketLaunch,
                    title = t("Optimalkan kode game", "Optimize game code"),
                    description = t("Agar game terpilih lebih lancar. Bisa beberapa menit.", "Smoother loading for the selected game. May take minutes."),
                    action = t("Jalankan", "Run"),
                    enabled = ready,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) { run(t("Kompilasi", "Compile"), "cmd package compile -m speed -f $pkg") }
                ActionTile(
                    icon = RemixIcons.CleaningServices,
                    title = t("Bersihkan latar belakang", "Clear background apps"),
                    description = t("Menutup proses latar yang aman ditutup.", "Closes background processes that are safe to close."),
                    action = t("Bersihkan", "Clear"),
                    enabled = status.rootGranted && !busy,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) { run("RAM", "am kill-all") }
            }
        }
        item {
            HubCard(RemixIcons.NotificationsOff, t("Jangan ganggu", "Do not disturb"), t("Saring notifikasi selama bermain.", "Filter notifications while playing."), index = 4) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(modifier = Modifier.weight(1f).pressBounce(), enabled = status.rootGranted && !busy, onClick = { run("DND", "cmd notification set_dnd priority") }) { Text(t("Aktifkan", "On")) }
                    OutlinedButton(modifier = Modifier.weight(1f).pressBounce(), enabled = status.rootGranted && !busy, onClick = { run("DND", "cmd notification set_dnd off") }) { Text(t("Matikan", "Off")) }
                }
            }
        }
        item {
            val colors = MaterialTheme.colorScheme
            val source = rememberPressScaleInteractionSource()
            Row(
                Modifier.fillMaxWidth().cardEnterAnimation(5).pressScale(source, 0.97f)
                    .clip(RoundedCornerShape(28.dp)).background(colors.primary)
                    .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onOpenProfiles)
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconBadge(
                    RemixIcons.Tune, size = 46.dp, shape = RoundedCornerShape(16.dp),
                    container = colors.onPrimary.copy(alpha = 0.16f), tint = colors.onPrimary,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t("Profil per game", "Per-game profiles"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onPrimary)
                    Text(t("Atur tweak berbeda untuk tiap game.", "Use different tweaks for each game."), style = MaterialTheme.typography.bodySmall, color = colors.onPrimary)
                }
                Icon(RemixIcons.ChevronRight, null, tint = colors.onPrimary)
            }
        }
    }
}

/** Kartu utama: game terpilih berganti dengan animasi, tombol main selalu di tempat yang sama. */
@Composable
private fun HubHero(
    game: HubGame?,
    games: List<HubGame>,
    loading: Boolean,
    emptyText: String,
    playText: String,
    onSelect: (HubGame) -> Unit,
    onPlay: () -> Unit,
) {
    val palette = LocalAetherPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cardEnterAnimation(0)
            .heroSurface()
            .padding(vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        AnimatedContent(
            targetState = game,
            transitionSpec = {
                (fadeIn(tween(240)) + scaleIn(spring(0.7f, Spring.StiffnessMediumLow), initialScale = 0.85f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.92f))
            },
            modifier = Modifier.padding(horizontal = 22.dp),
            label = "hubHero",
        ) { current ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                HubIcon(current, 84.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (current == null && loading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
                    } else {
                        Text(current?.label ?: emptyText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        current?.let { Text(it.pkg, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        // Deretan game menyentuh tepi kartu supaya terlihat bisa digeser.
        if (games.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 18.dp)) {
                items(games, key = { it.pkg }) { item ->
                    HubGameIcon(item, selected = item.pkg == game?.pkg) { onSelect(item) }
                }
            }
        }
        Button(onClick = onPlay, enabled = game != null, modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(54.dp).pressBounce()) {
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
