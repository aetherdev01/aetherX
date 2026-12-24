package com.aether.x.ui.tweak

import com.aether.x.ui.components.PageHeader
import com.aether.x.ui.components.aetherCardSurface
import com.aether.x.ui.components.cardEnterAnimation
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aether.x.core.locale.AppLanguage
import com.aether.x.core.locale.LocaleManager
import com.aether.x.core.permission.PrivilegeManager
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class HubGame(val pkg: String, val label: String)

private fun loadGames(context: Context): List<HubGame> {
    val pm = context.packageManager
    @Suppress("DEPRECATION")
    return pm.getInstalledApplications(0)
        .filter { it.category == ApplicationInfo.CATEGORY_GAME || it.flags and ApplicationInfo.FLAG_IS_GAME != 0 }
        .map { HubGame(it.packageName, pm.getApplicationLabel(it).toString()) }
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

    LaunchedEffect(Unit) {
        games = withContext(Dispatchers.IO) { loadGames(context) }
        selected = games?.firstOrNull()
    }

    fun run(name: String, vararg commands: String) {
        scope.launch {
            busy = true
            result = "$name..."
            val output = withContext(Dispatchers.IO) { Shell.cmd(*commands).exec() }
            result = if (output.isSuccess) {
                "$name: " + t("berhasil", "done")
            } else {
                "$name: " + t("gagal atau tidak didukung perangkat ini. ", "failed or unsupported. ") + output.out.lastOrNull().orEmpty()
            }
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
        if (!status.rootGranted) item {
            HubCard(t("Akses root diperlukan", "Root access required")) {
                Button(onClick = { PrivilegeManager.requestRoot() }) { Text(t("Minta akses", "Request access")) }
            }
        }
        item {
            val list = games
            when {
                list == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                list.isEmpty() -> Text(t("Belum ada game terdeteksi.", "No games detected."))
                else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.pkg }) { game ->
                        FilterChip(selected = game.pkg == pkg, onClick = { selected = game; result = "" }, label = { Text(game.label) })
                    }
                }
            }
        }
        item {
            Button(
                onClick = { pkg?.let { context.packageManager.getLaunchIntentForPackage(it) }?.let(context::startActivity) },
                enabled = pkg != null,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text(t("Mainkan", "Play")) }
        }
        if (result.isNotEmpty()) item { HubCard(result) {} }
        item {
            HubCard(t("Optimalkan kode game", "Optimize game code"), t("Kompilasi penuh agar buka dan main lebih lancar. Bisa beberapa menit.", "Full compile for smoother loading. May take minutes.")) {
                FilledTonalButton(enabled = ready, onClick = { run("Compile", "cmd package compile -m speed -f $pkg") }) { Text(t("Jalankan", "Run")) }
            }
        }
        item {
            HubCard(
                t("Resolusi dan batas FPS", "Resolution and FPS cap"),
                if (android13) t("Mulai ulang game setelah diterapkan. Sebagian game menolaknya.", "Restart the game after applying. Some games opt out.")
                else t("Butuh Android 13 atau lebih baru.", "Requires Android 13 or newer."),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1.0" to "100%", "0.9" to "90%", "0.8" to "80%", "0.7" to "70%").forEach { (v, label) ->
                        FilterChip(selected = scale == v, onClick = { scale = v }, label = { Text(label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 30, 40, 60, 90).forEach { v ->
                        FilterChip(selected = fps == v, onClick = { fps = v }, label = { Text(if (v == 0) "Auto" else "$v") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(enabled = ready && android13, onClick = {
                        val config = "mode=2,downscaleFactor=$scale" + if (fps > 0) ",fps=$fps" else ""
                        run(t("Terapkan", "Apply"), "device_config put game_overlay $pkg $config", "cmd game mode performance $pkg", "am force-stop $pkg")
                    }) { Text(t("Terapkan", "Apply")) }
                    TextButton(enabled = ready && android13, onClick = {
                        run("Reset", "device_config delete game_overlay $pkg", "cmd game mode standard $pkg", "am force-stop $pkg")
                    }) { Text("Reset") }
                }
            }
        }
        item {
            HubCard(t("Bersihkan latar belakang", "Clear background apps"), t("Menutup proses latar yang aman ditutup.", "Kills background processes that are safe to kill.")) {
                FilledTonalButton(enabled = status.rootGranted && !busy, onClick = { run("RAM", "am kill-all") }) { Text(t("Bersihkan", "Clear")) }
            }
        }
        item {
            HubCard(t("Jangan ganggu", "Do not disturb"), t("Saring notifikasi selama bermain.", "Filter notifications while playing.")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(enabled = status.rootGranted && !busy, onClick = { run("DND", "cmd notification set_dnd priority") }) { Text(t("Aktifkan", "On")) }
                    TextButton(enabled = status.rootGranted && !busy, onClick = { run("DND off", "cmd notification set_dnd off") }) { Text(t("Matikan", "Off")) }
                }
            }
        }
        item { OutlinedButton(onClick = onOpenProfiles, modifier = Modifier.fillMaxWidth()) { Text(t("Profil per game lanjutan", "Advanced per-game profiles")) } }
    }
}

@Composable
private fun HubCard(title: String, description: String = "", content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().cardEnterAnimation(index = 1).aetherCardSurface(RoundedCornerShape(28.dp))) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.Start) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (description.isNotEmpty()) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
