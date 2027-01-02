package com.aether.x.ui.tweak

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.x.core.apps.GameOptimizer
import com.aether.x.core.apps.GameProfileCatalog
import com.aether.x.core.locale.AppLanguage
import com.aether.x.core.locale.LocaleManager
import com.aether.x.core.permission.PrivilegeManager
import com.aether.x.ui.components.GameIcon
import com.aether.x.ui.components.Group
import com.aether.x.ui.components.GroupItem
import com.aether.x.ui.components.IconBadge
import com.aether.x.ui.components.LinkItem
import com.aether.x.ui.components.LiquidPillOption
import com.aether.x.ui.components.LiquidPillTabs
import com.aether.x.ui.components.LocalReduceMotionEnabled
import com.aether.x.ui.components.PageEdge
import com.aether.x.ui.components.PageHeader
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.cardEnterAnimation
import com.aether.x.ui.components.heroSurface
import com.aether.x.ui.components.pressBounce
import com.aether.x.ui.components.pressScale
import com.aether.x.ui.components.rememberPressScaleInteractionSource
import com.aether.x.ui.icons.RemixIcons
import com.aether.x.ui.theme.LocalAetherPalette
import com.topjohnwu.superuser.Shell
import kotlin.math.abs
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
    val pager = rememberPagerState { games?.size ?: 0 }
    val selected = games?.getOrNull(pager.currentPage)
    var scale by remember { mutableStateOf("1.0") }
    var fps by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var succeeded by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        GameProfileCatalog.installedGames(context.applicationContext).collect { installed ->
            games = installed.map { HubGame(it.packageName, it.label, it.icon) }
        }
    }

    val optimizing by GameOptimizer.state.collectAsStateWithLifecycle()
    optimizing?.takeIf { it.sheetVisible }?.let { state ->
        GameOptimizeSheet(state) { target ->
            context.packageManager.getLaunchIntentForPackage(target)?.let(context::startActivity)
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
    // Hasil perintah milik game sebelumnya tidak boleh terlihat seperti milik game yang baru dipilih.
    LaunchedEffect(pkg) { if (!busy) result = "" }
    val ready = status.rootGranted && pkg != null && !busy
    val android13 = Build.VERSION.SDK_INT >= 33

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PageEdge, end = PageEdge,
            top = contentPadding.calculateTopPadding() + 32.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { PageHeader("Game") }
        item {
            HubHero(
                game = selected,
                loading = games == null,
                emptyText = t("Belum ada game terdeteksi", "No games detected"),
                playText = t("Mainkan", "Play"),
                games = games.orEmpty(),
                pager = pager,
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
            Group(title = t("Resolusi dan batas FPS", "Resolution and FPS cap"), enterIndex = 2) {
                GroupItem {
                    Text(
                        if (android13) t("Game ditutup saat diterapkan. Sebagian game menolaknya.", "The game closes when applied. Some games opt out.")
                        else t("Butuh Android 13 atau lebih baru.", "Requires Android 13 or newer."),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAetherPalette.current.textSecondary,
                    )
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
        }
        item {
            Group(title = t("Alat cepat", "Quick tools"), enterIndex = 3) {
                LinkItem(
                    RemixIcons.RocketLaunch, t("Optimalkan kode game", "Optimize game code"),
                    onClick = {
                        if (optimizing != null) GameOptimizer.show()
                        else selected?.let { GameOptimizer.start(it.pkg, it.label, it.icon) }
                    },
                    description = optimizing?.let {
                        if (it.running) t("${it.label} sedang dioptimalkan. Ketuk untuk melihat.", "Optimizing ${it.label}. Tap to view.")
                        else t("${it.label} sudah selesai. Ketuk untuk melihat hasilnya.", "${it.label} is finished. Tap to see the result.")
                    } ?: t("Kompilasi penuh kode game terpilih. Bisa beberapa menit.", "Fully compiles the selected game's code. May take minutes."),
                    enabled = optimizing != null || ready,
                )
                LinkItem(
                    RemixIcons.CleaningServices, t("Bersihkan latar belakang", "Clear background apps"),
                    onClick = { run("RAM", "am kill-all") },
                    description = t("Menutup proses latar yang aman ditutup.", "Closes background processes that are safe to close."),
                    enabled = status.rootGranted && !busy, chevron = false,
                )
                LinkItem(
                    RemixIcons.Tune, t("Profil per game", "Per-game profiles"),
                    onClick = onOpenProfiles,
                    description = t("Atur tweak berbeda untuk tiap game.", "Use different tweaks for each game."),
                )
            }
        }
        item {
            Group(title = t("Jangan ganggu", "Do not disturb"), enterIndex = 4) {
                GroupItem {
                    Text(
                        t("Saring notifikasi selama bermain.", "Filter notifications while playing."),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAetherPalette.current.textSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(modifier = Modifier.weight(1f).pressBounce(), enabled = status.rootGranted && !busy, onClick = { run("DND", "cmd notification set_dnd priority") }) { Text(t("Aktifkan", "On")) }
                        OutlinedButton(modifier = Modifier.weight(1f).pressBounce(), enabled = status.rootGranted && !busy, onClick = { run("DND", "cmd notification set_dnd off") }) { Text(t("Matikan", "Off")) }
                    }
                }
            }
        }
    }
}

private val CoverSize = 112.dp

/** Geser ikon untuk memilih game; yang di tengah adalah game terpilih. */
@Composable
private fun HubHero(
    game: HubGame?,
    games: List<HubGame>,
    pager: PagerState,
    loading: Boolean,
    emptyText: String,
    playText: String,
    onPlay: () -> Unit,
) {
    val palette = LocalAetherPalette.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotionEnabled.current
    Column(
        modifier = Modifier.fillMaxWidth().cardEnterAnimation(0).heroSurface().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (games.isEmpty()) {
            GameIcon(null, CoverSize)
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                HorizontalPager(
                    state = pager,
                    pageSize = PageSize.Fixed(CoverSize),
                    pageSpacing = 14.dp,
                    contentPadding = PaddingValues(horizontal = ((maxWidth - CoverSize) / 2).coerceAtLeast(0.dp)),
                    beyondViewportPageCount = 1,
                    flingBehavior = PagerDefaults.flingBehavior(pager, pagerSnapDistance = PagerSnapDistance.atMost(6)),
                    key = { games.getOrNull(it)?.pkg ?: it },
                ) { page ->
                    val item = games.getOrNull(page) ?: return@HorizontalPager
                    val source = rememberPressScaleInteractionSource()
                    Box(
                        Modifier
                            .graphicsLayer {
                                // Dibaca di fase layer: geseran tidak menyusun ulang halaman.
                                val distance = (page - pager.currentPage - pager.currentPageOffsetFraction).coerceIn(-1.5f, 1.5f)
                                val away = abs(distance).coerceAtMost(1f)
                                val size = 1f - 0.24f * away
                                scaleX = size
                                scaleY = size
                                alpha = 1f - 0.45f * away
                                if (!reduceMotion) {
                                    rotationY = distance * -16f
                                    cameraDistance = 14f * density
                                }
                            }
                            .pressScale(source, 0.94f)
                            .clickable(source, null, onClickLabel = item.label, role = Role.Button) {
                                scope.launch { if (reduceMotion) pager.scrollToPage(page) else pager.animateScrollToPage(page) }
                            },
                    ) { GameIcon(item.icon, CoverSize, item.label) }
                }
            }
        }
        AnimatedContent(
            targetState = game?.pkg to (game?.label ?: emptyText),
            transitionSpec = {
                if (reduceMotion) fadeIn(tween(70)) togetherWith fadeOut(tween(60))
                else (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 3 }) togetherWith fadeOut(tween(110))
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            label = "hubTitle",
        ) { (pkg, title) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (pkg == null && loading) {
                    LinearProgressIndicator(Modifier.width(140.dp).clip(CircleShape))
                } else {
                    Text(title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (pkg != null) Text(pkg, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
